package online.toraka.dialogmenu;

import dev.keystone.task.Tasks;
import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.PaperDialog;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.common.ClientboundClearDialogPacket;
import net.minecraft.network.protocol.common.ClientboundShowDialogPacket;
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.scheduler.BukkitTask;

/** Owns optional native-Dialog cameras; all entity/packet changes run on the server thread. */
final class DialogCamera implements Listener {
    private static final String NAMESPACE = "dialogmenu_camera";
    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();
    private static BukkitTask ticker;

    private static final class Session {
        final Player player;
        final String owner;
        final CameraSettings settings;
        final CameraSettings.Point anchor;
        final CameraScene scene;
        final UUID world;
        final String token = UUID.randomUUID().toString().replace("-", "");
        final Set<Object> pending = ConcurrentHashMap.newKeySet();
        volatile boolean active = true;
        volatile boolean restore = true;
        int ticks;

        Session(Player player, String owner, CameraSettings settings) {
            this.player = player;
            this.owner = owner;
            this.settings = settings;
            Location eye = player.getEyeLocation();
            anchor = new CameraSettings.Point(eye.getX(), eye.getY(), eye.getZ());
            world = eye.getWorld().getUID();
            if (!settings.within(anchor, 64))
                throw new IllegalArgumentException("镜头路线须在玩家 64 格范围内");
            var handle = ((CraftPlayer) player).getHandle();
            if (handle.getCamera() != handle) throw new IllegalArgumentException("玩家已有其他摄像机会话");
            var first = settings.at(anchor, 0);
            if (!loaded(player, first)) throw new IllegalArgumentException("镜头起点区块未加载或高度越界");
            scene = new CameraScene(handle, first);
        }
    }

    /** Called before constructing a page, so its ESC action can refer to the camera token. */
    static boolean prepare(Player player, String menu) {
        String owner = menu.split("/", 2)[0];
        CameraSettings settings = MenuRuntime.camera(owner);
        Session current = SESSIONS.get(player.getUniqueId());
        if (current != null
                && current.active
                && current.owner.equals(owner)
                && current.settings.equals(settings)) return true;
        if (current != null) finish(current, true, false);
        if (settings.mode().equals("none")) return true;
        try {
            if (!player.isOnline()
                    || player.isDead()
                    || player.isInsideVehicle()
                    || player.isSleeping())
                throw new IllegalArgumentException("请在存活、未乘坐载具且清醒时打开镜头菜单");
            Session session = new Session(player, owner, settings);
            SESSIONS.put(player.getUniqueId(), session);
            try {
                session.scene.show();
                if (ticker == null)
                    ticker =
                            Bukkit.getScheduler()
                                    .runTaskTimer(
                                            DialogMenu.getPluginInstance(),
                                            DialogCamera::tick,
                                            1,
                                            1);
            } catch (RuntimeException error) {
                finish(session, true, false);
                throw error;
            }
            return true;
        } catch (RuntimeException error) {
            player.sendMessage("DialogMenu：自动镜头无法打开：" + error.getMessage());
            MenuLog.warning("自动镜头 " + owner + "：" + error.getMessage());
            return false;
        }
    }

    /** Native ESC must notify the server; an empty 1px exit keeps the canvas layout intact. */
    static ActionButton escape(Player player) {
        Session session = SESSIONS.get(player.getUniqueId());
        if (session == null || !session.active) return null;
        return ActionButton.create(
                Component.empty(),
                null,
                1,
                DialogAction.customClick(Key.key(NAMESPACE, session.token + "/close"), null));
    }

    static void show(Player player, Dialog dialog) {
        Session session = SESSIONS.get(player.getUniqueId());
        Object holder = null;
        if (session != null && session.active) {
            holder = PaperDialog.bukkitToMinecraftHolder(dialog);
            session.pending.add(holder);
        }
        try {
            player.showDialog(dialog);
        } catch (RuntimeException error) {
            if (session != null) {
                if (holder != null) session.pending.remove(holder);
                finish(session, true, false);
            }
            throw error;
        }
    }

    /** Read-only Netty observation: foreign screens/clear/camera packets invalidate immediately. */
    static void sent(UUID uuid, Object packet) {
        if (SESSIONS.isEmpty()) return;
        if (packet instanceof BundlePacket<?> bundle) {
            for (Object part : bundle.subPackets()) sent(uuid, part);
            return;
        }
        Session session = SESSIONS.get(uuid);
        if (session == null) return;
        if (packet instanceof ClientboundGameEventPacket mode
                && mode.getEvent() == ClientboundGameEventPacket.CHANGE_GAME_MODE
                && packet != session.scene.previewModePacket) session.scene.externalGameMode();
        boolean foreign = packet instanceof ClientboundClearDialogPacket;
        if (packet instanceof ClientboundShowDialogPacket dialog)
            foreign = !session.pending.remove(dialog.dialog());
        if (packet instanceof ClientboundSetCameraPacket && packet != session.scene.cameraPacket) {
            session.restore = false;
            foreign = true;
        }
        if (foreign && session.active) {
            session.active = false;
            Tasks.run(() -> finish(session, session.restore, false));
        }
    }

    private static void tick() {
        for (Session session : new ArrayList<>(SESSIONS.values())) {
            Player player = session.player;
            if (!session.active || !player.isOnline()) {
                finish(session, session.restore, false);
                continue;
            }
            if (player.isDead()
                    || !player.hasPermission("playersettings.use")
                    || !player.getWorld().getUID().equals(session.world)
                    || ++session.ticks >= 12000) {
                finish(session, true, true);
                continue;
            }
            try {
                var pose = session.settings.at(session.anchor, session.ticks / 20.0);
                if (!loaded(player, pose)) {
                    player.sendMessage("DialogMenu：镜头进入未加载区域，已恢复视角。");
                    finish(session, true, true);
                } else session.scene.move(pose);
            } catch (RuntimeException error) {
                finish(session, true, true);
                MenuLog.warning("自动镜头停止：" + error.getMessage());
            }
        }
    }

    private static boolean loaded(Player player, CameraSettings.Pose pose) {
        var p = pose.position();
        var world = player.getWorld();
        return p.y() >= world.getMinHeight()
                && p.y() < world.getMaxHeight()
                && world.isChunkLoaded(
                        ((int) Math.floor(p.x())) >> 4, ((int) Math.floor(p.z())) >> 4);
    }

    private static void finish(Session session, boolean restore, boolean close) {
        if (!SESSIONS.remove(session.player.getUniqueId(), session)) return;
        session.active = false;
        session.pending.clear();
        MenuDialog.forget(session.player.getUniqueId());
        TemplateDialog.forget(session.player.getUniqueId());
        try {
            if (session.player.isOnline()) {
                session.scene.close(restore && session.restore);
                if (close) session.player.closeDialog();
            }
        } finally {
            if (SESSIONS.isEmpty() && ticker != null) {
                ticker.cancel();
                ticker = null;
            }
        }
    }

    static void shutdown() {
        for (Session session : new ArrayList<>(SESSIONS.values())) finish(session, true, true);
    }

    private static void abort(Player player) {
        Session session = SESSIONS.get(player.getUniqueId());
        if (session != null) finish(session, true, true);
    }

    @EventHandler
    public void click(PlayerCustomClickEvent event) {
        if (!event.getIdentifier().namespace().equals(NAMESPACE)
                || !(event.getCommonConnection() instanceof PlayerGameConnection connection))
            return;
        Player player = connection.getPlayer();
        String route = event.getIdentifier().value();
        Tasks.sync(
                () -> {
                    Session session = player == null ? null : SESSIONS.get(player.getUniqueId());
                    if (session != null && route.equals(session.token + "/close")) {
                        abort(player);
                    }
                });
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        Session session = SESSIONS.get(event.getPlayer().getUniqueId());
        if (session != null) finish(session, false, false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void teleport(PlayerTeleportEvent event) {
        abort(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void move(PlayerMoveEvent event) {
        if (!(event instanceof PlayerTeleportEvent) && event.hasChangedPosition())
            abort(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void mode(PlayerGameModeChangeEvent event) {
        abort(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void damage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player) abort(player);
    }

    @EventHandler
    public void death(PlayerDeathEvent event) {
        abort(event.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void inventory(InventoryOpenEvent event) {
        if (event.getPlayer() instanceof Player player) abort(player);
    }
}
