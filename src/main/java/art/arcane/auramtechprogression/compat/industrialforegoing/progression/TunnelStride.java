package art.arcane.auramtechprogression.compat.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistAdaptations.Perk;
import com.buuz135.industrial.item.infinity.item.ItemInfinityDrill;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.level.BlockEvent;

final class TunnelStride {
    private static final String GUARD = "AuramTunnelStride";

    private static boolean armed(ServerPlayer player) {
        var tool = player.getMainHandItem();
        return tool.getItem() instanceof ItemInfinityDrill && tool.hasTag() && tool.getTag().getBoolean(GUARD);
    }

    static void breakBlock(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || !armed(player)
                || IndustrialistAdaptations.benefit(player, Perk.CHARGE) == 0) return;
        if (!safe(player, event.getPos(), false)) {
            event.setCanceled(true);
            player.displayClientMessage(net.minecraft.network.chat.Component.literal("Drill stopped at a fluid pocket."), true);
        }
    }

    private static boolean safe(ServerPlayer player, BlockPos pos, boolean seal) {
        var level = player.serverLevel();
        for (var side : Direction.values()) {
            var edge = pos.relative(side);
            if (!level.hasChunkAt(edge)) return false;
            if (!level.getFluidState(edge).isEmpty() && (!seal || !pave(player, edge))) return false;
        }
        return level.getFluidState(pos).isEmpty();
    }

    private static boolean pave(ServerPlayer player, BlockPos pos) {
        var supply = player.getOffhandItem();
        if (!supply.is(Items.COBBLESTONE) || !FieldWorkshop.place(player, Perk.CHARGE, pos, Blocks.COBBLESTONE.defaultBlockState())) return false;
        supply.shrink(1);
        return true;
    }

    static void tick(ServerPlayer player) {
        if (!armed(player) || !player.getOffhandItem().is(Items.COBBLESTONE) || player.isPassenger() || player.fallDistance > 1) return;
        var floor = player.blockPosition().below();
        if (player.level().isEmptyBlock(floor) && FieldWorkshop.rank(player, Perk.CHARGE, floor) >= 2) pave(player, floor);
    }

    static boolean tap(ServerPlayer player, BlockPos pos) {
        int rank = FieldWorkshop.rank(player, Perk.CHARGE, pos);
        if (rank == 0) return false;
        var stack = player.getMainHandItem();
        if (player.getOffhandItem().is(Items.TORCH)) {
            stack.getOrCreateTag().putBoolean(GUARD, !armed(player));
            return FieldWorkshop.say(player, armed(player) ? "Fluid stop on." : "Fluid stop off.");
        }
        if (rank < 3 || !armed(player) || !player.getOffhandItem().is(Items.COBBLESTONE)) return false;
        var level = player.serverLevel();
        var tool = (ItemInfinityDrill) stack.getItem();
        int cuts = 0;
        steps: for (int step = 0; step < 3; step++) {
            var foot = pos.relative(player.getDirection(), step).above(step);
            for (int height = 2; height >= 0; height--) {
                var cut = foot.above(height);
                if (!IndustrialistAdaptations.access(player, Perk.CHARGE, cut)) break steps;
                var target = level.getBlockState(cut);
                if (target.isAir()) continue;
                if (!tool.enoughFuel(stack) || level.getBlockEntity(cut) != null || target.getDestroySpeed(level, cut) < 0
                        || !target.is(BlockTags.MINEABLE_WITH_PICKAXE) && !target.is(BlockTags.MINEABLE_WITH_SHOVEL)
                        || !safe(player, cut, true)) break steps;
                var state = level.getBlockState(cut);
                if (!state.is(target.getBlock()) || level.getBlockEntity(cut) != null || state.getDestroySpeed(level, cut) < 0) break steps;
                int xp = ForgeHooks.onBlockBreakEvent(level, player.gameMode.getGameModeForPlayer(), player, cut);
                if (xp < 0 || state != level.getBlockState(cut) || !state.onDestroyedByPlayer(level, cut, player, true, state.getFluidState())) break steps;
                tool.consumeFuel(stack);
                state.getBlock().destroy(level, cut, state);
                Block.getDrops(state, level, cut, null, player, stack).forEach(drop -> Block.popResource(level, cut, drop));
                state.getBlock().popExperience(level, cut, xp);
                cuts++;
            }
            if (level.isEmptyBlock(foot.below()) && !pave(player, foot.below())) break;
        }
        return FieldWorkshop.say(player, "Cut " + cuts + " blocks. Turn and tap again for the next flight.");
    }
}
