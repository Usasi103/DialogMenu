package online.toraka.dialogmenu;

import java.util.List;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.phys.Vec3;

/** One empty client-only display, never inserted into the server world or its entity tracker. */
final class CameraScene {
    private final ServerPlayer viewer;
    private final Display.TextDisplay camera;
    final Packet<?> cameraPacket;
    final ClientboundGameEventPacket previewModePacket =
            new ClientboundGameEventPacket(ClientboundGameEventPacket.CHANGE_GAME_MODE, 3);
    private volatile boolean ownsPreviewMode = true;

    CameraScene(ServerPlayer viewer, CameraSettings.Pose first) {
        this.viewer = viewer;
        camera = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, viewer.level());
        camera.setNoGravity(true);
        camera.getEntityData().set(Display.DATA_POS_ROT_INTERPOLATION_DURATION_ID, 1);
        position(first);
        cameraPacket = new ClientboundSetCameraPacket(camera);
    }

    void show() {
        var spawn =
                new ClientboundAddEntityPacket(
                        camera.getId(),
                        camera.getUUID(),
                        camera.getX(),
                        camera.getY(),
                        camera.getZ(),
                        camera.getXRot(),
                        camera.getYRot(),
                        camera.getType(),
                        0,
                        Vec3.ZERO,
                        camera.getYRot());
        var data =
                new ClientboundSetEntityDataPacket(
                        camera.getId(), camera.getEntityData().getNonDefaultValues());
        viewer.connection.send(new ClientboundBundlePacket(List.of(spawn, data)));
        // Spectator presentation hides the hand and HUD without changing the real game mode.
        viewer.connection.send(previewModePacket);
        viewer.connection.send((ClientboundSetCameraPacket) cameraPacket);
    }

    void move(CameraSettings.Pose pose) {
        position(pose);
        viewer.connection.send(ClientboundEntityPositionSyncPacket.of(camera));
    }

    private void position(CameraSettings.Pose pose) {
        var p = pose.position();
        camera.setPos(p.x(), p.y(), p.z());
        camera.setYRot(pose.yaw());
        camera.setXRot(pose.pitch());
    }

    void close(boolean restore) {
        if (restore) viewer.connection.send(new ClientboundSetCameraPacket(viewer));
        if (ownsPreviewMode)
            viewer.connection.send(
                    new ClientboundGameEventPacket(
                            ClientboundGameEventPacket.CHANGE_GAME_MODE,
                            viewer.gameMode.getGameModeForPlayer().getId()));
        viewer.connection.send(new ClientboundRemoveEntitiesPacket(camera.getId()));
    }

    void externalGameMode() {
        ownsPreviewMode = false;
    }
}
