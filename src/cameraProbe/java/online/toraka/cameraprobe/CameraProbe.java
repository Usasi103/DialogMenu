package online.toraka.cameraprobe;

import com.mojang.authlib.GameProfile;

import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.*;
import net.minecraft.network.protocol.game.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.Optional;



/** Isolated server/protocol validation; never shipped in the production JAR. */
public final class CameraProbe extends JavaPlugin {
    private ServerPlayer handle;
    private EmbeddedChannel channel;
    private final ArrayDeque<Object> outbound = new ArrayDeque<>();
    private ClientboundShowDialogPacket last;
    private int dialogs, clears, assertions, moves, spawns, restores, removes, foreignId;
    private boolean started, failed;
    private float clientMode = -1;
    private final java.util.Set<Integer> cameraIds = new java.util.HashSet<>();
    private Object session;
    private String staleExit, source;
    private org.bukkit.Location original;

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (started) return true;
        started = true;
        try {
            spawn();
            player().setGravity(false);
            original = player().getLocation().clone();
            Bukkit.getScheduler().runTaskTimer(this, this::pump, 1, 1);
            later(5, () -> open("demo-camera"));
            later(10, () -> {
                check(count() == 1, "camera session opened");
                check(clientMode == 3, "preview hides hand and HUD on client only");
                check(moves > 0 && spawns == 1, "client-only camera spawned and moving");
                check(last.dialog().value().common().canCloseWithEscape(), "native Dialog permits ESC");
                check(last.dialog().value().onCancel().orElseThrow() instanceof CustomAll, "ESC has server callback");
                session = camera();
                staleExit = exit();
                templateClick("reset");
            });
            later(15, () -> {
                check(camera() == session && spawns == 1, "refresh retains scene and timeline");
                templateClick("next");
            });
            later(20, () -> {
                check(camera() == session && spawns == 1, "page navigation retains scene");
                check(dialogs >= 3 && moves >= 10, "clickable Dialog redraws while background keeps moving");
                click(exit());
            });
            later(25, () -> {
                check(count() == 0 && restores == 1 && removes == 1, "ESC restores view and removes camera");
                check(clientMode == handle.gameMode.getGameModeForPlayer().getId(), "ESC restores real client game mode");
                open("demo-camera-path");
            });
            later(30, () -> {
                check(count() == 1 && spawns == 2, "route camera opened");
                click(staleExit);
                check(count() == 1, "stale ESC cannot close new session");
                player().closeDialog();
            });
            later(35, () -> {
                check(count() == 0 && restores == 2, "external clear cleans camera");
                open("demo-camera");
            });
            later(40, () -> {
                foreign(player());
                pump();
            });
            later(45, () -> {
                check(count() == 0 && restores == 3, "foreign Dialog restores camera");
                check(last.dialog().value().common().title().getString().equals("外来菜单"), "foreign Dialog remains visible");
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "dmenu reload");
                pump();
                check(count() == 0, "reload cannot reopen obsolete camera menu");
                open("demo-camera");
            });
            later(50, () -> {
                var other = new net.minecraft.world.entity.Display.TextDisplay(net.minecraft.world.entity.EntityTypes.TEXT_DISPLAY, handle.level());
                foreignId = restores;
                handle.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.CHANGE_GAME_MODE, 1));
                handle.connection.send(new ClientboundSetCameraPacket(other));
                pump();
            });
            later(55, () -> {
                check(count() == 0 && restores == foreignId, "foreign camera takes ownership without reset");
                check(clientMode == 1, "foreign client game mode is not overwritten on cleanup");
                open("demo-camera");
            });
            later(60, () -> {
                var file = pluginFolder().resolve("menus/demo-camera.yml");
                source = Files.readString(file);
                Files.writeString(file, source.replace("Mode: orbit", "Mode: unknown"));
                session = camera();
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "dmenu reload");
                check(camera() == session, "invalid reload preserves active scene");
                check(Files.readString(file).contains("Mode: unknown"), "invalid reload preserves original disk bytes");
                Files.writeString(file, source);
            });
            later(65, () -> {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "dmenu reload");
                check(count() == 0, "successful reload closes camera");
                open("demo-camera-path");
            });
            later(70, () -> {
                templateClick("close");
            });
            later(75, () -> {
                check(count() == 0, "close button cleans camera");
                open("demo-camera");
            });
            later(80, () -> {
                player().performCommand("dmenu open demo-dialogue");
                pump();
                check(count() == 0, "ordinary menu restores camera");
                open("demo-camera");
            });
            later(85, () -> {
                Bukkit.getPluginManager().callEvent(new org.bukkit.event.player.PlayerMoveEvent(player(), original, original.clone().add(0.1,0,0)));
                check(count() == 0, "movement closes camera");
                open("demo-camera");
            });
            later(90, () -> {
                check(original.equals(player().getLocation()), "real location remains unchanged");
                check(player().getGameMode() == org.bukkit.GameMode.SURVIVAL, "real game mode remains unchanged");
                check(player().getInventory().contains(org.bukkit.Material.DIAMOND, 7), "inventory remains unchanged");
                check(handle.getCamera() == handle, "server player camera remains unchanged");
                var settings = pluginFolder().resolve("menus/demo-settings.yml");
                Files.writeString(settings, Files.readString(settings) + "\nCamera: {Mode: orbit}\n");
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "dmenu reload");
                open("demo-settings");
            });
            later(95, () -> {
                check(count() == 1, "settings menu supports camera");
                var s = sessions("MenuDialog").get(player().getUniqueId());
                var view = s.getClass().getDeclaredMethod("view"); view.setAccessible(true);
                var loader = Bukkit.getPluginManager().getPlugin("DialogMenu").getClass().getClassLoader();
                var type = Class.forName("online.toraka.dialogmenu.MenuDialog", true, loader);
                var method = type.getDeclaredMethod("searchDialog", Player.class, view.getReturnType());
                method.setAccessible(true); method.invoke(null, player(), view.invoke(s)); pump();
                check(count() == 1 && last.dialog().value().onCancel().orElseThrow() instanceof CustomAll, "search retains camera and has ESC callback");
                click(exit());
            });
            later(100, () -> {
                check(count() == 0, "search ESC restores camera");
                open("demo-camera");
            });
            later(105, () -> {
                Bukkit.getPluginManager().disablePlugin(Bukkit.getPluginManager().getPlugin("DialogMenu"));
                pump();
                check(count() == 0 && spawns == removes, "disable removes every client-only camera: spawned="+spawns+" removed="+removes+" active="+count());
                check(clientMode == handle.gameMode.getGameModeForPlayer().getId(), "disable restores client game mode");
                getLogger().info("CAMERA_PROBE_PASS assertions="+assertions+" movements="+moves+" dialogs="+dialogs);
                handle.connection.disconnect(net.minecraft.network.chat.Component.literal("Probe complete"));
            });
        } catch (Throwable error) { fail(error); }
        return true;
    }

    private java.nio.file.Path pluginFolder() {
        return Bukkit.getPluginManager().getPlugin("DialogMenu").getDataFolder().toPath();
    }
    private Player player() { return handle.getBukkitEntity(); }
    private void open(String id) { player().performCommand("dmenu open "+id); pump(); }
    private String exit() { return ((CustomAll)last.dialog().value().onCancel().orElseThrow()).id().toString(); }
    private void click(String id) {
        handle.connection.handleCustomClickAction(new ServerboundCustomClickActionPacket(Identifier.parse(id), Optional.empty())); pump();
    }
    private void templateClick(String action) throws Exception {
        Object s = sessions("TemplateDialog").get(player().getUniqueId());
        var token = s.getClass().getDeclaredMethod("token"); token.setAccessible(true);
        click("dialogmenu_dialogue:"+token.invoke(s)+"/"+action);
    }
    private Map<?,?> sessions(String name) throws Exception {
        Class<?> type = Class.forName("online.toraka.dialogmenu."+name, true, Bukkit.getPluginManager().getPlugin("DialogMenu").getClass().getClassLoader());
        var field = type.getDeclaredField("SESSIONS"); field.setAccessible(true); return (Map<?,?>)field.get(null);
    }
    private Object camera() throws Exception { return sessions("DialogCamera").get(player().getUniqueId()); }
    private int count() throws Exception { return sessions("DialogCamera").size(); }

    private static void foreign(Player player) {
        player.showDialog(
                io.papermc.paper.dialog.Dialog.create(
                        factory ->
                                factory.empty()
                                        .base(
                                                io.papermc.paper.registry.data.dialog.DialogBase
                                                        .builder(
                                                                net.kyori.adventure.text.Component
                                                                        .text("外来菜单"))
                                                        .build())
                                        .type(
                                                io.papermc.paper.registry.data.dialog.type
                                                        .DialogType.notice())));
    }


    private void spawn() {
        var server = ((CraftServer) Bukkit.getServer()).getServer();
        var level = ((CraftWorld) Bukkit.getWorlds().getFirst()).getHandle();
        var profile =
                new GameProfile(
                        UUIDUtil.createOfflinePlayerUUID("CameraProbe"), "CameraProbe");
        handle = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        channel =
                new EmbeddedChannel(
                        new ChannelOutboundHandlerAdapter() {
                            @Override
                            public void write(
                                    ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
                                outbound.add(msg);
                                promise.setSuccess();
                            }
                        });
        channel.pipeline().addLast("packet_handler", new ChannelInboundHandlerAdapter());
        connection.channel = channel;
        connection.address = new InetSocketAddress("127.0.0.1", 41125);
        server.getPlayerList()
                .placeNewPlayer(
                        connection, handle, CommonListenerCookie.createInitial(profile, false));
        var connections = server.getConnection().getConnections();
        synchronized (connections) {
            connections.add(connection);
        }
        player().setInvulnerable(true);
        player().getInventory().clear();
        player().getInventory()
                .addItem(new org.bukkit.inventory.ItemStack(org.bukkit.Material.DIAMOND, 7));
    }



    private void pump() {
        if (channel == null) return;
        try {
            channel.runPendingTasks();
            while (!outbound.isEmpty()) packet(outbound.removeFirst());
        } catch (Throwable error) { fail(error); }
    }
    private void packet(Object packet) throws Exception {
        if (packet instanceof net.minecraft.network.protocol.BundlePacket<?> bundle) {
            for (Object part: bundle.subPackets()) packet(part);
        } else if (packet instanceof ClientboundShowDialogPacket dialog) {
            last = dialog; dialogs++;
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), handle.registryAccess());
            try {
                ClientboundShowDialogPacket.STREAM_CODEC.encode(buffer, dialog);
                ClientboundShowDialogPacket.STREAM_CODEC.decode(buffer);
            } finally { buffer.release(); }
        } else if (packet instanceof ClientboundGameEventPacket mode && mode.getEvent() == ClientboundGameEventPacket.CHANGE_GAME_MODE) clientMode = mode.getParam();
        else if (packet instanceof ClientboundClearDialogPacket) clears++;
        else if (packet instanceof ClientboundAddEntityPacket add && add.getType() == net.minecraft.world.entity.EntityTypes.TEXT_DISPLAY) {
            spawns++; cameraIds.add(add.getId());
            check(handle.level().getEntity(add.getId()) == null, "camera entity never added to server world");
        } else if (packet instanceof ClientboundEntityPositionSyncPacket) moves++;
        else if (packet instanceof ClientboundSetCameraPacket set) {
            var field = set.getClass().getDeclaredField("cameraId"); field.setAccessible(true);
            if (field.getInt(set) == handle.getId()) restores++;
        } else if (packet instanceof ClientboundRemoveEntitiesPacket removed) {
            for (int id : removed.entityIds()) if (cameraIds.remove(id)) removes++;
        }
        else if (packet instanceof ClientboundKeepAlivePacket keep) handle.connection.handleKeepAlive(new ServerboundKeepAlivePacket(keep.getId()));
        else if (packet instanceof ClientboundPlayerPositionPacket position) {
            handle.connection.handleAcceptTeleportPacket(
                            new ServerboundAcceptTeleportationPacket(position.id(),
                                    position.change().position().x(), position.change().position().y(), position.change().position().z(),
                                    position.change().yRot(), position.change().xRot()));
        }
    }
    private void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        assertions++; getLogger().info("PASS "+message);
    }
    private void later(long ticks, Checked body) {
        Bukkit.getScheduler().runTaskLater(this, () -> { if (!failed) try { pump(); body.run(); } catch(Throwable error) { fail(error); } }, ticks);
    }
    private void fail(Throwable error) {
        if (!failed) { failed=true; getLogger().log(java.util.logging.Level.SEVERE,"CAMERA_PROBE_FAIL",error); }
    }
    private interface Checked { void run() throws Exception; }
}
