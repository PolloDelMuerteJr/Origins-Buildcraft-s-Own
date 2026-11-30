package name.modid.client;

import name.modid.CompassTeleportManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.util.math.MathHelper;

public class CompassTeleportClient implements ClientModInitializer {

    private static Rotation rotation;

    @Override
    public void onInitializeClient() {

        ClientPlayNetworking.registerGlobalReceiver(
                CompassTeleportManager.UNLOCK_ROTATION_PACKET,

                (client, handler, buf, responseSender) -> {

                    client.execute(() -> {
                        rotation = null;
                    });
                }
        );

        ClientPlayNetworking.registerGlobalReceiver(
                CompassTeleportManager.ROTATE_PACKET,

                (client, handler, buf, responseSender) -> {

                    float targetYaw = buf.readFloat();
                    float targetPitch = buf.readFloat();
                    int duration = buf.readVarInt();

                    client.execute(() -> {

                        if (client.player == null) {
                            return;
                        }

                        rotation = new Rotation(
                                client.player.getYaw(),
                                client.player.getPitch(),
                                targetYaw,
                                targetPitch,
                                duration
                        );
                    });
                }
        );


        ClientTickEvents.END_CLIENT_TICK.register(client -> {

            if (rotation == null) {
                return;
            }

            if (client.player == null) {
                rotation = null;
                return;
            }

            // Only advance the animation during the initial rotation
            if (rotation.ticks < rotation.duration) {
                rotation.ticks++;
            }

            float progress = Math.min(
                    1.0F,
                    rotation.ticks / (float) rotation.duration
            );

            // Smooth start and finish
            float smoothProgress =
                    progress * progress * (3.0F - 2.0F * progress);

            // Calculate interpolated rotation
            float yaw = rotation.startYaw +
                    MathHelper.wrapDegrees(
                            rotation.targetYaw - rotation.startYaw
                    ) * smoothProgress;

            float pitch = MathHelper.lerp(
                    smoothProgress,
                    rotation.startPitch,
                    rotation.targetPitch
            );

            // Apply rotation
            client.player.setYaw(yaw);
            client.player.setPitch(pitch);

            client.player.setHeadYaw(yaw);
            client.player.setBodyYaw(yaw);
        });
    }


    private static class Rotation {

        float startYaw;
        float startPitch;

        float targetYaw;
        float targetPitch;

        int duration;
        int ticks = 0;


        Rotation(
                float startYaw,
                float startPitch,
                float targetYaw,
                float targetPitch,
                int duration
        ) {
            this.startYaw = startYaw;
            this.startPitch = startPitch;

            this.targetYaw = targetYaw;
            this.targetPitch = targetPitch;

            this.duration = duration;
        }
    }
}