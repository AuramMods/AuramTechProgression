package art.arcane.auramtechprogression.compat.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistAdaptations.Perk;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;

final class RubberPatch {
    private static final Map<ServerPlayer, LinkedHashSet<BlockPos>> patches = new HashMap<>();

    static boolean tap(ServerPlayer player, BlockPos pos, Direction face) {
        var level = player.serverLevel();
        int rank = FieldWorkshop.rank(player, Perk.RUBBER, pos);
        if (rank == 0) return false;
        if (player.getMainHandItem().is(Items.SHEARS)) {
            var sheet = patches.get(player);
            if (rank < 3 || sheet == null || !sheet.contains(pos) || !sheet.contains(pos.above())
                    || !IndustrialistAdaptations.access(player, Perk.RUBBER, pos.above())) return false;
            var lower = level.getBlockState(pos);
            if (lower.is(Blocks.DARK_OAK_DOOR)) {
                ((DoorBlock) lower.getBlock()).setOpen(player, level, lower, pos, !lower.getValue(DoorBlock.OPEN));
                return true;
            }
            if (!lower.is(Blocks.BLACK_STAINED_GLASS) || !level.getBlockState(pos.above()).is(Blocks.BLACK_STAINED_GLASS)) return false;
            var door = Blocks.DARK_OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, player.getDirection()).setValue(DoorBlock.OPEN, true);
            if (!door.canSurvive(level, pos)) return FieldWorkshop.say(player, "Open the patch above a solid floor.");
            var bottom = BlockSnapshot.create(level.dimension(), level, pos);
            var top = BlockSnapshot.create(level.dimension(), level, pos.above());
            if (!level.setBlock(pos, door, 18) || !level.setBlock(pos.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 18)
                    || ForgeEventFactory.onMultiBlockPlace(player, java.util.List.of(bottom, top), Direction.UP)) {
                bottom.restore(true, false);
                top.restore(true, false);
                return false;
            }
            return FieldWorkshop.say(player, "Passage open. Use the door to close it.");
        }
        var start = pos.relative(face);
        var side = face.getAxis().isVertical() ? Direction.EAST : face.getClockWise();
        var up = face.getAxis().isVertical() ? Direction.NORTH : Direction.UP;
        int radius = rank > 1 ? 1 : 0;
        int sealed = 0;
        for (int row = -radius; row <= radius; row++) for (int col = -radius; col <= radius; col++) {
            var leak = start.relative(side, col).relative(up, row);
            if (!level.hasChunkAt(leak) || !level.getBlockState(leak).is(Blocks.WATER)
                    || !FieldWorkshop.place(player, Perk.RUBBER, leak, Blocks.BLACK_STAINED_GLASS.defaultBlockState())) continue;
            if (sealed++ == 0) player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
            var sheet = patches.computeIfAbsent(player, ignored -> new LinkedHashSet<>());
            sheet.add(leak);
            if (sheet.size() > 144) sheet.remove(sheet.iterator().next());
        }
        return FieldWorkshop.say(player, sealed == 0 ? "Aim at the wall beside flowing water." : "Sealed " + sealed + (sealed == 1 ? " block." : " blocks."));
    }

    static void clear(ServerPlayer player) {
        patches.remove(player);
    }
}
