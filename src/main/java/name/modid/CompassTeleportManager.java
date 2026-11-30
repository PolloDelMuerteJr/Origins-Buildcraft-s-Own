package name.modid;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

import java.util.*;
import java.util.function.Consumer;

public class CompassTeleportManager {

    public static final Identifier UNLOCK_ROTATION_PACKET =
            new Identifier("origin-buildcrafts-own", "unlock_rotation");

    public static final Identifier ROTATE_PACKET =
            new Identifier("origin-buildcrafts-own", "compass_rotate");

    private static final Map<UUID, TeleportTask> TASKS = new HashMap<>();

    private static final int ROTATION_TICKS = 20;

    public static void register() {

        ServerTickEvents.END_SERVER_TICK.register(server -> {

            Iterator<Map.Entry<UUID, TeleportTask>> iterator =
                    TASKS.entrySet().iterator();

            while (iterator.hasNext()) {

                Map.Entry<UUID, TeleportTask> entry = iterator.next();

                UUID uuid = entry.getKey();
                TeleportTask task = entry.getValue();

                ServerPlayerEntity player =
                        server.getPlayerManager().getPlayer(uuid);

                // Cancel if the player disconnected, died, or changed dimension
                if (player == null || !player.isAlive()
                        || !player.getWorld().getRegistryKey().equals(task.dimension)) {

                    iterator.remove();
                    continue;
                }

                task.ticks++;

                // Stage 1: Finish rotating
                if (!task.isCharging) {
                    if (task.ticks >= task.chargeTicks && task.ticks >= 20) {

                        player.setYaw(task.targetYaw);
                        player.setPitch(task.targetPitch);
                        player.setHeadYaw(task.targetYaw);
                        player.setBodyYaw(task.targetYaw);

                        task.isCharging = true;
                        task.ticks = 0;
                    }
                }

                else {

                    // Keep the player's server-side rotation locked
                    player.setYaw(task.targetYaw);
                    player.setPitch(task.targetPitch);
                    player.setHeadYaw(task.targetYaw);
                    player.setBodyYaw(task.targetYaw);

                    if (task.ticks >= task.chargeTicks && task.ticks >= 20) {

                        // Unlock the camera
                        PacketByteBuf buf = PacketByteBufs.create();

                        ServerPlayNetworking.send(
                                player,
                                UNLOCK_ROTATION_PACKET,
                                buf
                        );

                        // Teleport
                        task.teleport.accept(player);

                        iterator.remove();
                    }
                }
            }
        });
    }


    public static void begin(
            ServerPlayerEntity player,
            double x,
            double y,
            double z,
            Consumer<ServerPlayerEntity> teleport
    ) {

        UUID uuid = player.getUuid();

        // Prevent multiple simultaneous teleport sequences
        if (TASKS.containsKey(uuid)) {
            return;
        }

        // Calculate the direction towards the destination
        double dx = x - player.getX();
        double dy = y - player.getY();
        double dz = z - player.getZ();

        double horizontalDistance = Math.sqrt(dx * dx + dz * dz);

        float targetYaw = (float) (
                Math.toDegrees(Math.atan2(dz, dx)) - 90.0
        );

        float targetPitch = (float) (
                -Math.toDegrees(Math.atan2(dy, horizontalDistance))
        );

        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);

        int chargeTicks = (int) ((Math.pow(((distance-10)/3.2), 1/1.2) * 10) / 2);

        // Send the rotation information to the client
        if (!ServerPlayNetworking.canSend(player, ROTATE_PACKET)) {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeFloat(targetYaw);
        buf.writeFloat(targetPitch);
        buf.writeVarInt(ROTATION_TICKS);

        ServerPlayNetworking.send(player, ROTATE_PACKET, buf);

        // Create the teleport task
        TASKS.put(uuid, new TeleportTask(
                targetYaw,
                targetPitch,
                player.getWorld().getRegistryKey(),
                chargeTicks,
                teleport
        ));

    }


    private static class TeleportTask {

        int chargeTicks;
        float targetYaw;
        float targetPitch;

        int ticks = 0;

        boolean isCharging = false;

        RegistryKey<World> dimension;

        Consumer<ServerPlayerEntity> teleport;


        TeleportTask(
                float targetYaw,
                float targetPitch,
                RegistryKey<World> dimension,
                int chargeTicks,
                Consumer<ServerPlayerEntity> teleport
        ) {
            this.targetYaw = targetYaw;
            this.targetPitch = targetPitch;
            this.dimension = dimension;
            this.chargeTicks = chargeTicks;
            this.teleport = teleport;
        }
    }
}