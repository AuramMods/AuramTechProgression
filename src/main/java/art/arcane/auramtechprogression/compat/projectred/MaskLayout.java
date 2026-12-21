package art.arcane.auramtechprogression.compat.projectred;

import mrtjp.projectred.fabrication.engine.ICTileType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import static art.arcane.auramtechprogression.compat.projectred.ElectricianControls.tell;

public final class MaskLayout {
    private static final String KEY = "auram.mask.v1";
    private static final String[] FIELDS = {"_x", "_y", "_z", "_id", "orient", "shape", "connMask"};
    private static final int MAX = 8192;

    private MaskLayout() {}

    public static void copy(CompoundTag source, CompoundTag result) {
        if (source.contains(KEY, Tag.TAG_BYTE_ARRAY)) {
            result.putByteArray(KEY, source.getByteArray(KEY).clone());
            return;
        }
        var tiles = source.getCompound("tile_map").getList("tiles", Tag.TAG_COMPOUND);
        if (tiles.isEmpty() || tiles.size() > MAX) return;
        byte[] data = new byte[tiles.size() * FIELDS.length];
        int offset = 0;
        for (int index = 0; index < tiles.size(); index++) {
            var tile = tiles.getCompound(index);
            for (var key : FIELDS) data[offset++] = tile.getByte(key);
        }
        result.putByteArray(KEY, data);
    }

    private static Map<BlockPos, Integer> tiles(CompoundTag tag) {
        var result = new LinkedHashMap<BlockPos, Integer>();
        var data = tag.getByteArray(KEY);
        if (data.length > MAX * FIELDS.length || data.length % FIELDS.length != 0) return result;
        for (int offset = 0; offset < data.length; offset += FIELDS.length) {
            var tile = new BlockPos(data[offset], data[offset + 1], data[offset + 2]);
            int part = 0;
            for (int index = 3; index < FIELDS.length; index++) part = part << 8 | data[offset + index] & 255;
            result.put(tile, part);
        }
        return result;
    }

    private static String label(int type) {
        return Arrays.stream(ICTileType.values()).filter(tile -> tile.getID() == type).findFirst()
                .map(tile -> tile.name().toLowerCase(Locale.ROOT).replace('_', ' ')).orElse("tile " + type);
    }

    static void project(ServerPlayer player, BlockPos pos, CompoundTag mask, CompoundTag live, int rank, boolean list) {
        var expected = tiles(mask);
        var installed = tiles(live);
        if (expected.isEmpty() || installed.isEmpty()) {
            boolean same = live.getString("flat_map").equals(mask.getString("flat_map"));
            tell(player, "Compiled circuits " + (same ? "match" : "differ") + ". Replot both layouts for coordinates (up to 8192 tiles).");
            return;
        }
        var parts = new TreeMap<Integer, Integer>();
        var differences = new ArrayList<String>();
        var all = new LinkedHashMap<>(expected);
        installed.forEach(all::putIfAbsent);
        int extent = 1;
        for (var cell : all.keySet()) extent = Math.max(extent, Math.max(Math.abs(cell.getX()), Math.abs(cell.getZ())));
        int marks = 0;
        for (var entry : all.entrySet()) {
            var cell = entry.getKey();
            int type = entry.getValue() >>> 24;
            boolean match = entry.getValue().equals(installed.get(cell)) && expected.containsKey(cell);
            if (match) parts.merge(type, 1, Integer::sum);
            else if (rank >= 2) {
                String reason = !expected.containsKey(cell) ? "Extra" : !installed.containsKey(cell) ? "Missing" : type >= 80 ? "Crossed" : "Changed";
                differences.add(reason + " " + label(type) + " at " + cell.toShortString());
            }
            if (marks++ >= 384) continue;
            var color = match ? new Vector3f(.1f, 1, .4f) : rank >= 2 ? new Vector3f(1, .1f, .1f)
                    : expected.containsKey(cell) ? new Vector3f(.2f, .6f, 1) : new Vector3f(1, .8f, .1f);
            player.serverLevel().sendParticles(player, new DustParticleOptions(color, type >= 80 ? .45f : .9f), false,
                    pos.getX() + .5 + cell.getX() * .48 / extent, pos.getY() + .35 + cell.getY() * .04,
                    pos.getZ() + .5 + cell.getZ() * .48 / extent, 1, 0, 0, 0, 0);
        }
        tell(player, "Green: " + parts.values().stream().mapToInt(Integer::intValue).sum() + " matching tiles of " + all.size()
                + (rank >= 2 ? ". Red: " + differences.size() + " differences." : ". Blue: mask. Gold: installed.")
                + (marks > 384 ? " Showing 384 tiles." : ""));
        differences.stream().limit(8).forEach(message -> tell(player, message));
        if (rank >= 3 && list) parts.forEach((type, count) -> tell(player, count + " × " + label(type)));
    }
}
