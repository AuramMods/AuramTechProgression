package art.arcane.auramtechprogression.compat.projecte;

import moze_intel.projecte.utils.EMCHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;

import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import java.util.WeakHashMap;

import static art.arcane.auramtechprogression.compat.projecte.Alchemy.tell;
import static art.arcane.auramtechprogression.compat.projecte.EquivalenceAdaptations.Perk.DIVINING;

public final class DivinersCut {
    private static final Map<ServerPlayer, Bearing> PREVIOUS = new WeakHashMap<>();
    private static final Map<ServerPlayer, Bearing> SWEEPS = new WeakHashMap<>();
    private record Bearing(ResourceKey<Level> dimension, BlockPos start, BlockPos richest, long value, long time) {}

    private DivinersCut() {}

    public static boolean begin(ServerPlayer player, UseOnContext use) {
        SWEEPS.remove(player);
        if (!visible(player, use.getClickedPos())) return false;
        SWEEPS.put(player, new Bearing(player.level().dimension(), use.getClickedPos(), null, 0, player.level().getGameTime()));
        return true;
    }

    public static boolean visible(ServerPlayer player, BlockPos pos) {
        return EquivalenceAdaptations.permits(player, DIVINING, 1, pos, false);
    }

    public static void read(ServerPlayer player, BlockPos pos, long value) {
        var current = SWEEPS.get(player);
        if (current != null && value > current.value) {
            SWEEPS.put(player, new Bearing(current.dimension, current.start, pos.immutable(), value, current.time));
        }
    }

    public static void finish(ServerPlayer player, UseOnContext use) {
        var result = SWEEPS.remove(player);
        if (result == null || result.richest == null) return;
        var previous = PREVIOUS.put(player, result);
        var delta = Vec3.atCenterOf(result.richest).subtract(Vec3.atCenterOf(result.start.relative(use.getClickedFace()))).normalize();
        for (int step = 1; step <= 8; step++) {
            var mark = use.getClickLocation().add(delta.scale(step * 0.12));
            player.serverLevel().sendParticles(player, ParticleTypes.END_ROD, false, mark.x, mark.y, mark.z, 1, 0, 0, 0, 0);
        }
        String bearing = String.format(java.util.Locale.ROOT, "Richest: %s. Direction X %.2f Y %.2f Z %.2f.",
                Alchemy.emc(result.value), delta.x, delta.y, delta.z);
        if (previous != null && previous.dimension == result.dimension && !previous.start.equals(result.start)
                && result.time - previous.time <= 600 && result.richest.equals(previous.richest)
                && EquivalenceAdaptations.permits(player, DIVINING, 2, result.richest, false)) {
            bearing += " Bearings meet at " + result.richest.toShortString();
        }
        tell(player, bearing);
    }

    static void trade(ServerPlayer player, BlockPos start) {
        var sample = player.getOffhandItem();
        long buy = Alchemy.price(player, sample);
        if (buy <= 0 || !(sample.getItem() instanceof BlockItem block) || !Alchemy.ordinary(block.getBlock().defaultBlockState())) return;
        var level = player.serverLevel();
        var ore = level.getBlockState(start);
        var account = Alchemy.account(player);
        if (!ore.is(Tags.Blocks.ORES) || ore.hasBlockEntity() || account == null) return;
        var pick = player.getInventory().items.stream().filter(tool -> tool.getItem() instanceof PickaxeItem
                && tool.isCorrectToolForDrops(ore) && tool.isDamageableItem()).findFirst().orElse(ItemStack.EMPTY);
        if (pick.isEmpty()) {
            tell(player, "Carry a suitable pickaxe.");
            return;
        }
        var pending = new ArrayDeque<BlockPos>();
        var visited = new HashSet<BlockPos>();
        pending.add(start);
        int traded = 0;
        while (!pending.isEmpty() && traded < 16 && !pick.isEmpty()) {
            var pos = pending.remove();
            if (!visited.add(pos) || !EquivalenceAdaptations.permits(player, DIVINING, 3, pos, true) || level.getBlockState(pos) != ore) continue;
            var drops = Block.getDrops(ore, level, pos, null, player, pick);
            if (drops.size() != 1) continue;
            var drop = drops.get(0);
            long sell = EMCHelper.getEmcSellValue(drop);
            if (sell <= 0) continue;
            var change = BigInteger.valueOf(sell).multiply(BigInteger.valueOf(drop.getCount())).subtract(BigInteger.valueOf(buy));
            if (account.getEmc().add(change).signum() < 0) break;
            if (!Alchemy.replace(player, pos, ore, block.getBlock().defaultBlockState(), () -> {
                var balance = account.getEmc().add(change);
                if (balance.signum() < 0 || Alchemy.price(player, sample) != buy || pick.isEmpty()) return false;
                account.setEmc(balance);
                pick.hurtAndBreak(1, player, ignored -> {});
                return true;
            })) continue;
            traded++;
            for (var side : Direction.values()) pending.add(pos.relative(side));
        }
        if (traded > 0) account.syncEmc(player);
        tell(player, "Traded " + traded + " ore blocks. Used the pick once per block and settled the EMC difference.");
    }
}
