package art.arcane.auramtechprogression.compat.networking;

import appeng.core.definitions.AEBlocks;
import appeng.server.services.compass.CompassService;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.util.Arrays;

public final class ImpactSurvey {
    private static final ThreadLocal<long[]> SKIP = new ThreadLocal<>();

    public static boolean skip(int chunkX, int chunkZ) {
        var marked = SKIP.get();
        return marked != null && Arrays.binarySearch(marked, ChunkPos.asLong(chunkX, chunkZ)) >= 0;
    }

    static void tap(ServerPlayer player, BlockPos pos) {
        int rank = NetworkingAdaptations.benefit(player, NetworkingAdaptations.Perk.CHARGE);
        var level = player.serverLevel();
        var persistent = player.getPersistentData().getCompound(ServerPlayer.PERSISTED_NBT_TAG);
        String name = "auram.craters." + level.dimension().location();
        var skipped = persistent.getLongArray(name);
        var map = player.getOffhandItem();
        if (rank == 3 && map.isEmpty() && level.getBlockState(pos).is(AEBlocks.SKY_STONE_BLOCK.block())) {
            long chunk = new ChunkPos(pos).toLong();
            if (skipped.length >= 256 && Arrays.binarySearch(skipped, chunk) < 0) {
                NetworkingTools.say(player, "You already marked 256 crater chunks here.");
                return;
            }
            persistent.putLongArray(name, java.util.stream.LongStream.concat(Arrays.stream(skipped), java.util.stream.LongStream.of(chunk))
                    .distinct().sorted().limit(256).toArray());
            NetworkingTools.say(player, "Survey will skip this crater chunk.");
            return;
        }
        var data = map.is(Items.FILLED_MAP) ? MapItem.getSavedData(map, level) : null;
        if (data == null || data.dimension != level.dimension()) {
            NetworkingTools.say(player, "Hold a filled map of this dimension in your off hand.");
            return;
        }
        var here = player.chunkPosition();
        var origin = here.getMiddleBlockPosition(pos.getY());
        int radius = 63 << data.scale;
        if (Math.abs(data.centerX - origin.getX()) > radius || Math.abs(data.centerZ - origin.getZ()) > radius) {
            NetworkingTools.say(player, "Use a map that covers this spot.");
            return;
        }
        CompassService.Result reading;
        if (rank == 3 && skipped.length != 0) SKIP.set(skipped);
        try {
            reading = CompassService.getDirection(level, here, 174);
        } finally {
            SKIP.remove();
        }
        if (!reading.hasResult()) {
            NetworkingTools.say(player, "No unmarked meteorite nearby.");
            return;
        }
        double east = -Math.sin(reading.radians());
        double south = -Math.cos(reading.radians());
        var target = origin.offset((int) Math.round(east * Math.sqrt(reading.distance())), 0,
                (int) Math.round(south * Math.sqrt(reading.distance())));
        var previous = persistent.getCompound(name + ".bearing");
        var last = BlockPos.of(previous.getLong("origin"));
        boolean crossed = rank >= 2 && previous.contains("target") && new ChunkPos(target).toLong() == previous.getLong("target")
                && Math.abs((origin.getX() - last.getX()) * south - (origin.getZ() - last.getZ()) * east) > 8;
        boolean found = reading.spin() || crossed;
        String marker = "impact:" + new ChunkPos(target).toLong() + ":" + (found ? "found" : here.toLong());
        var decorations = map.getOrCreateTag().getList("Decorations", 10);
        for (int index = 0; index < decorations.size(); index++) {
            if (marker.equals(decorations.getCompound(index).getString("id"))) {
                NetworkingTools.say(player, found ? "Search the chunk around " + target.getX() + ", " + target.getZ() + "."
                        : "You already marked this bearing. Move sideways for another.");
                return;
            }
        }
        if (decorations.size() + (found ? 1 : 5) > 128) {
            NetworkingTools.say(player, "This map is full. Use another map.");
            return;
        }
        if (found) {
            MapItemSavedData.addTargetDecoration(map, target, marker, MapDecoration.Type.RED_X);
            NetworkingTools.say(player, "Search the chunk around " + target.getX() + ", " + target.getZ() + ".");
        } else {
            MapItemSavedData.addTargetDecoration(map, origin, marker, MapDecoration.Type.BLUE_MARKER);
            for (int step = 1; step <= 4; step++) {
                double length = step * (8 << data.scale);
                var point = origin.offset((int) Math.round(east * length), 0, (int) Math.round(south * length));
                MapItemSavedData.addTargetDecoration(map, point, marker + ":" + step, MapDecoration.Type.RED_MARKER);
            }
            var bearing = new CompoundTag();
            bearing.putLong("origin", origin.asLong());
            bearing.putLong("target", new ChunkPos(target).toLong());
            persistent.put(name + ".bearing", bearing);
            NetworkingTools.say(player, "Follow the red marks from blue. Move sideways for another bearing.");
        }
        data.tickCarriedBy(player, map);
    }
}
