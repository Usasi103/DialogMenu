package online.toraka.dialogmenu;

import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import io.netty.util.AttributeKey;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.key.Key;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundResourcePackPopPacket;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.network.protocol.login.ClientboundLoginFinishedPacket;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;

/**
 * Read-only resource-pack bookkeeping on the players' Netty channels, before and after
 * PlayerJoinEvent.
 *
 * <p>Real server traffic uses zero-allocation Mojang-mapped {@code instanceof} checks directly on
 * {@link Packet} instances, avoiding {@code Class.getSimpleName()} and reflection on the Netty IO
 * thread. A lightweight non-{@link Packet} fallback remains for unit tests that inject synthetic
 * record doubles into an {@code EmbeddedChannel}.
 */
final class ResourcePackPackets {

    static final String OBSERVER = "dialogmenu_resource_pack_observer";
    static final String CRAFT_ENGINE_OBSERVER = "dialogmenu_resource_pack_observer_ce";
    static final String CRAFT_ENGINE_HANDLER = "craftengine_player_channel_handler";
    static final String PACKET_HANDLER = "packet_handler";
    private static final AttributeKey<UUID> PLAYER_ID =
            AttributeKey.valueOf("dialogmenu:resource_pack_player");
    private static final Key LISTENER_KEY = Key.key("dialogmenu", "resource_pack_observer");
    private static final String HOLDER = "io.papermc.paper.network.ChannelInitializeListenerHolder";
    private static final String LISTENER = "io.papermc.paper.network.ChannelInitializeListener";

    private static final Set<Channel> CHANNELS = ConcurrentHashMap.newKeySet();
    private static final Map<String, Method> ACCESSORS = new ConcurrentHashMap<>();
    private static volatile boolean hooked;
    private static volatile PackLoadTracker tracker;

    private ResourcePackPackets() {}

    /** Hooks new connections and the players already online. */
    static void start(PackLoadTracker target) {
        track(target);
        try {
            ClassLoader loader = Bukkit.getServer().getClass().getClassLoader();
            Class<?> holder = Class.forName(HOLDER, true, loader);
            Class<?> listenerType = Class.forName(LISTENER, true, loader);
            InvocationHandler handler =
                    (proxy, method, args) -> {
                        switch (method.getName()) {
                            case "afterInitChannel" -> {
                                inject((Channel) args[0], null);
                                return null;
                            }
                            case "hashCode" -> {
                                return System.identityHashCode(proxy);
                            }
                            case "equals" -> {
                                return proxy == args[0];
                            }
                            case "toString" -> {
                                return "DialogMenu resource-pack observer";
                            }
                            default -> {
                                return null;
                            }
                        }
                    };
            Object listener =
                    Proxy.newProxyInstance(loader, new Class<?>[] {listenerType}, handler);
            holder.getMethod("addListener", Key.class, listenerType)
                    .invoke(null, LISTENER_KEY, listener);
            hooked = true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            MenuLog.warning("无法监听新连接的资源包状态：" + error.getClass().getSimpleName() + "；只在玩家进服后记录。");
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            joined(player);
        }
    }

    /** Where observed responses are recorded (package-private for the channel tests). */
    static void track(PackLoadTracker target) {
        tracker = target;
    }

    /** A player that joined without the observer (or before the plugin enabled) gets it now. */
    static void joined(Player player) {
        Channel channel = channel(player);
        if (channel != null) {
            inject(channel, player.getUniqueId());
        }
    }

    /** Adds the observer unless the channel has it; {@code known} binds a player's channel. */
    static void inject(Channel channel, UUID known) {
        if (known != null && channel.attr(PLAYER_ID).get() == null) {
            channel.attr(PLAYER_ID).set(known);
            channel.closeFuture().addListener(future -> closed(channel, known));
        }
        ChannelPipeline pipeline = channel.pipeline();
        if (pipeline.get(OBSERVER) != null) {
            return;
        }
        Observer observer = new Observer(true);
        try {
            if (pipeline.get(PACKET_HANDLER) != null) {
                pipeline.addBefore(PACKET_HANDLER, OBSERVER, observer);
            } else {
                pipeline.addLast(OBSERVER, observer);
            }
            CHANNELS.add(channel);
        } catch (RuntimeException alreadyThere) {
            // Another thread added it first, or the channel is closing.
        }
    }

    private static void closed(Channel channel, UUID uuid) {
        CHANNELS.remove(channel);
        PackLoadTracker target = tracker;
        if (target != null) {
            target.forget(uuid);
        }
    }

    /** Direct CraftPlayer channel lookup on Paper; returns null for non-CraftBukkit test mocks. */
    private static Channel channel(Player player) {
        if (player instanceof CraftPlayer craft) {
            return craft.getHandle().connection.connection.channel;
        }
        return null;
    }

    private static void bindLogin(Channel channel, UUID uuid) {
        channel.attr(PLAYER_ID).set(uuid);
        channel.closeFuture().addListener(future -> closed(channel, uuid));
        // CraftEngine consumes configuration-stage responses. The observer normally sits ahead
        // of its handler; if CraftEngine was placed first, observe its input as well. Only the
        // public pipeline API is used; nothing is replaced, cancelled or changed.
        ChannelPipeline pipeline = channel.pipeline();
        if (pipeline.get(CRAFT_ENGINE_HANDLER) != null
                && pipeline.get(CRAFT_ENGINE_OBSERVER) == null
                && !ahead(pipeline, OBSERVER, CRAFT_ENGINE_HANDLER)) {
            pipeline.addBefore(CRAFT_ENGINE_HANDLER, CRAFT_ENGINE_OBSERVER, new Observer(false));
            CHANNELS.add(channel);
        }
    }

    private static boolean ahead(ChannelPipeline pipeline, String first, String second) {
        List<String> names = pipeline.names();
        int a = names.indexOf(first);
        int b = names.indexOf(second);
        return a >= 0 && b >= 0 && a < b;
    }

    /** Hot path for real Minecraft packets: zero reflection and zero string allocation. */
    private static void outgoingPacket(Channel channel, Packet<?> packet) {
        UUID bound = channel.attr(PLAYER_ID).get();
        if (bound != null) {
            DialogCamera.sent(bound, packet);
            AnimationDialog.sent(bound, packet);
            TemplateDialog.sent(bound, packet);
            outgoingResourcePack(bound, packet);
        }
        if (packet instanceof ClientboundLoginFinishedPacket login && login.gameProfile() != null) {
            bindLogin(channel, login.gameProfile().id());
        }
    }

    private static void outgoingResourcePack(UUID uuid, Object packet) {
        PackLoadTracker target = tracker;
        if (target == null) {
            return;
        }
        if (packet instanceof BundlePacket<?> bundle) {
            for (Object inner : bundle.subPackets()) {
                if (inner != null) {
                    outgoingResourcePack(uuid, inner);
                }
            }
        } else if (packet instanceof ClientboundResourcePackPushPacket push) {
            target.record(uuid, push.id(), false);
        } else if (packet instanceof ClientboundResourcePackPopPacket pop) {
            Optional<UUID> id = pop.id();
            if (id.isPresent()) {
                target.record(uuid, id.get(), false);
            } else {
                target.forget(uuid);
            }
        }
    }

    private static void incomingPacket(Channel channel, Packet<?> packet) {
        if (!(packet instanceof ServerboundResourcePackPacket response)) {
            return;
        }
        UUID uuid = channel.attr(PLAYER_ID).get();
        PackLoadTracker target = tracker;
        if (uuid == null || target == null) {
            return;
        }
        target.record(
                uuid,
                response.id(),
                response.action() == ServerboundResourcePackPacket.Action.SUCCESSFULLY_LOADED);
    }

    // --- Fallback path strictly for non-Packet synthetic test doubles on EmbeddedChannel ---

    private static Object field(Object target, String name) throws ReflectiveOperationException {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException next) {
                // Declared on a superclass.
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static Object read(Object packet, String name) throws ReflectiveOperationException {
        Class<?> type = packet.getClass();
        Method accessor =
                ACCESSORS.computeIfAbsent(
                        type.getName() + "#" + name,
                        key -> {
                            try {
                                Method method = type.getMethod(name);
                                method.setAccessible(true);
                                return method;
                            } catch (NoSuchMethodException missing) {
                                return null;
                            }
                        });
        if (accessor != null) {
            return accessor.invoke(packet);
        }
        return field(packet, name);
    }

    private static UUID profileId(Object profile) throws ReflectiveOperationException {
        Method id;
        try {
            id = profile.getClass().getMethod("id");
        } catch (NoSuchMethodException older) {
            id = profile.getClass().getMethod("getId");
        }
        return (UUID) id.invoke(profile);
    }

    private static void outgoingSynthetic(Channel channel, Object packet)
            throws ReflectiveOperationException {
        UUID bound = channel.attr(PLAYER_ID).get();
        if (bound != null) {
            DialogCamera.sent(bound, packet);
            AnimationDialog.sent(bound, packet);
            TemplateDialog.sent(bound, packet);
            outgoingSynthetic(bound, packet);
        }
        if (!packet.getClass().getSimpleName().equals("ClientboundLoginFinishedPacket")) {
            return;
        }
        Object profile = read(packet, "gameProfile");
        if (profile != null) {
            bindLogin(channel, profileId(profile));
        }
    }

    private static void outgoingSynthetic(UUID uuid, Object packet)
            throws ReflectiveOperationException {
        PackLoadTracker target = tracker;
        if (target == null) {
            return;
        }
        switch (packet.getClass().getSimpleName()) {
            case "ClientboundBundlePacket" -> {
                Object contents = read(packet, "subPackets");
                if (contents instanceof Iterable<?> packets) {
                    for (Object inner : packets) {
                        if (inner != null) {
                            outgoingSynthetic(uuid, inner);
                        }
                    }
                }
            }
            case "ClientboundResourcePackPushPacket" -> {
                if (read(packet, "id") instanceof UUID id) {
                    target.record(uuid, id, false);
                }
            }
            case "ClientboundResourcePackPopPacket" -> {
                if (read(packet, "id") instanceof Optional<?> id) {
                    if (id.isPresent() && id.get() instanceof UUID pack) {
                        target.record(uuid, pack, false);
                    } else if (id.isEmpty()) {
                        target.forget(uuid);
                    }
                }
            }
            default -> {}
        }
    }

    private static void incomingSynthetic(Channel channel, Object packet)
            throws ReflectiveOperationException {
        if (!packet.getClass().getSimpleName().equals("ServerboundResourcePackPacket")) {
            return;
        }
        UUID uuid = channel.attr(PLAYER_ID).get();
        PackLoadTracker target = tracker;
        if (uuid == null || target == null) {
            return;
        }
        if (!(read(packet, "id") instanceof UUID pack)) {
            return;
        }
        if (!(read(packet, "action") instanceof Enum<?> action)) {
            return;
        }
        target.record(uuid, pack, action.name().equals("SUCCESSFULLY_LOADED"));
    }

    /** Observes decoded packets through Netty's public pipeline API and passes each on as is. */
    private static final class Observer extends ChannelDuplexHandler {
        private final boolean outbound;
        private boolean warned;

        Observer(boolean outbound) {
            this.outbound = outbound;
        }

        @Override
        public void channelRead(ChannelHandlerContext context, Object message) throws Exception {
            if (message instanceof Packet<?> nms) {
                try {
                    incomingPacket(context.channel(), nms);
                } catch (Exception | LinkageError error) {
                    warn("无法读取资源包响应：", error);
                }
            } else if (!(message instanceof ByteBuf)) {
                try {
                    incomingSynthetic(context.channel(), message);
                } catch (Exception | LinkageError error) {
                    warn("无法读取资源包响应：", error);
                }
            }
            super.channelRead(context, message);
        }

        @Override
        public void write(ChannelHandlerContext context, Object message, ChannelPromise promise)
                throws Exception {
            if (outbound) {
                if (message instanceof Packet<?> nms) {
                    try {
                        outgoingPacket(context.channel(), nms);
                    } catch (Exception | LinkageError error) {
                        warn("无法读取资源包发送记录：", error);
                    }
                } else if (!(message instanceof ByteBuf)) {
                    try {
                        outgoingSynthetic(context.channel(), message);
                    } catch (Exception | LinkageError error) {
                        warn("无法读取资源包发送记录：", error);
                    }
                }
            }
            super.write(context, message, promise);
        }

        private void warn(String prefix, Throwable error) {
            if (!warned) {
                warned = true;
                MenuLog.warning(prefix + error.getClass().getSimpleName());
            }
        }
    }

    /** Stops observing: no new connections, and every added observer is removed. */
    static void shutdown() {
        if (hooked) {
            try {
                ClassLoader loader = Bukkit.getServer().getClass().getClassLoader();
                Class.forName(HOLDER, true, loader)
                        .getMethod("removeListener", Key.class)
                        .invoke(null, LISTENER_KEY);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                // The server is stopping; new connections no longer matter.
            }
            hooked = false;
        }
        for (Channel channel : CHANNELS) {
            channel.eventLoop()
                    .execute(
                            () -> {
                                remove(channel, OBSERVER);
                                remove(channel, CRAFT_ENGINE_OBSERVER);
                            });
        }
        CHANNELS.clear();
        ACCESSORS.clear();
        tracker = null;
    }

    private static void remove(Channel channel, String name) {
        ChannelHandler handler = channel.pipeline().get(name);
        if (handler != null) {
            channel.pipeline().remove(name);
        }
    }
}
