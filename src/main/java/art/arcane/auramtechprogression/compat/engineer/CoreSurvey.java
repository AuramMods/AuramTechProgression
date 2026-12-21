package art.arcane.auramtechprogression.compat.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerAdaptations.Perk;
import blusunrize.immersiveengineering.api.excavator.ExcavatorHandler;
import blusunrize.immersiveengineering.common.items.CoresampleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.Vec3;

import java.util.stream.Collectors;

final class CoreSurvey {
    private static final String LOG = "AuramCoreSurvey";

    static boolean tap(ServerPlayer player, BlockPos pos) {
        var hand = player.getMainHandItem();
        var off = player.getOffhandItem();
        boolean preview = hand.is(Items.FILLED_MAP) && FieldKit.is(off, "hammer");
        if (!preview && (!(hand.getItem() instanceof CoresampleItem) || !off.is(Items.FILLED_MAP))) return false;
        var map = preview ? hand : off;
        int rank = FieldKit.rank(player, Perk.SAMPLE, pos);
        if (rank == 0 || preview && rank < 3) return false;
        var data = MapItem.getSavedData(map, player.level());
        if (data == null || !data.dimension.equals(player.level().dimension())) return false;
        var samples = map.getOrCreateTag().getList(LOG, Tag.TAG_COMPOUND);
        if (preview) {
            if (samples.isEmpty()) return FieldKit.say(player, "Pin a sample first.");
            return wheel(player, pos);
        }
        var coords = CoresampleItem.getCoords(hand);
        if (coords == null || !data.dimension.equals(CoresampleItem.getDimension(hand))) return false;
        int radius = 63 << data.scale;
        if (Math.abs(coords.x() - data.centerX) > radius || Math.abs(coords.z() - data.centerZ) > radius)
            return FieldKit.say(player, "This map does not cover the sample.");
        var veins = CoresampleItem.getVeins(player.level(), hand);
        String minerals = veins.stream().map(vein -> vein.getType().getPlainName().replace('_', ' ')).collect(Collectors.joining(", "));
        if (minerals.isEmpty()) minerals = "No deposit";
        var pin = new BlockPos(coords.x(), 0, coords.z());
        CompoundTag nearest = null;
        double distance = Double.MAX_VALUE;
        for (int index = 0; index < samples.size(); index++) {
            var entry = samples.getCompound(index);
            var other = BlockPos.of(entry.getLong("Site"));
            if (other.equals(pin)) return FieldKit.say(player, minerals + " at " + coords.x() + ", " + coords.z());
            if (!entry.getString("Minerals").equals(minerals) && other.distSqr(pin) < distance) {
                nearest = entry;
                distance = other.distSqr(pin);
            }
        }
        if (samples.size() >= 32) return FieldKit.say(player, "Use another map for more samples.");
        var sample = new CompoundTag();
        sample.putLong("Site", pin.asLong());
        sample.putString("Minerals", minerals);
        samples.add(sample);
        map.addTagElement(LOG, samples);
        MapItemSavedData.addTargetDecoration(map, pin, "core_" + pin.asLong(), veins.isEmpty() ? MapDecoration.Type.RED_X : MapDecoration.Type.BLUE_MARKER);
        if (rank >= 2 && nearest != null) {
            var other = BlockPos.of(nearest.getLong("Site"));
            var edge = BlockPos.containing(Vec3.atLowerCornerOf(pin).lerp(Vec3.atLowerCornerOf(other), .5));
            MapItemSavedData.addTargetDecoration(map, edge, "edge_" + pin.asLong(), MapDecoration.Type.RED_MARKER);
            FieldKit.say(player, "Likely edge near " + edge.getX() + ", " + edge.getZ() + " (red pin).");
        }
        var lore = map.getOrCreateTagElement("display").getList("Lore", Tag.TAG_STRING);
        String message = minerals + " at " + coords.x() + ", " + coords.z();
        lore.add(net.minecraft.nbt.StringTag.valueOf(Component.Serializer.toJson(Component.literal(message))));
        map.getOrCreateTagElement("display").put("Lore", lore);
        return FieldKit.say(player, message);
    }

    private static boolean wheel(ServerPlayer player, BlockPos pos) {
        var side = player.getDirection().getClockWise();
        var center = Vec3.atCenterOf(pos).add(0, 3, 0);
        var axis = Vec3.atLowerCornerOf(side.getNormal());
        for (int step = 0; step < 48; step++) {
            double angle = step * Math.PI / 24;
            FieldKit.point(player, ParticleTypes.END_ROD, center.add(axis.scale(3 * Math.cos(angle))).add(0, 3 * Math.sin(angle), 0));
        }
        for (int along = -2; along <= 3; along++) for (int high = 0; high < 3; high++) {
            FieldKit.point(player, ParticleTypes.ELECTRIC_SPARK, Vec3.atCenterOf(pos.relative(side, 4).relative(player.getDirection(), along).above(high)));
        }
        var deposits = ExcavatorHandler.getMineralWorldInfo(player.level(), pos).getAllVeins();
        if (deposits.isEmpty()) return FieldKit.say(player, "No vein under the wheel.");
        for (var pair : deposits) {
            var vein = pair.getFirst();
            var name = vein.getMineral(player.level()).getPlainName().replace('_', ' ');
            int remaining = Math.max(0, ExcavatorHandler.mineralVeinYield - vein.getDepletion());
            FieldKit.say(player, name + ": " + (ExcavatorHandler.mineralVeinYield == 0 ? "unlimited" : remaining + " draws left")
                    + ", " + Math.round(100 * (1 - vein.getFailChance(pos))) + "% site efficiency before ore losses.");
        }
        return true;
    }
}
