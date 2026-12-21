package art.arcane.auramtechprogression.compat.forging;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import slimeknights.tconstruct.library.tools.context.ToolHarvestContext;
import slimeknights.tconstruct.library.tools.definition.module.mining.IsEffectiveToolHook;
import slimeknights.tconstruct.library.tools.helper.ToolHarvestLogic;
import slimeknights.tconstruct.library.tools.nbt.ToolStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static art.arcane.auramtechprogression.compat.field.FieldActions.tell;
import static art.arcane.auramtechprogression.compat.forging.ForgingAdaptations.*;
import static art.arcane.auramtechprogression.compat.forging.ForgingAdaptations.Perk.CADENCE;

final class QuarryCut {
    private static final String SAVED = "auramForgingCut";
    enum Shape {
        STAIRS(1), ARCH(2), SHAFT(2), CUSTOM(3);
        final int minimum;
        Shape(int minimum) { this.minimum = minimum; }
        static Shape of(ItemStack off) {
            if (off.is(Items.STONE_STAIRS)) return STAIRS;
            if (off.is(Items.STONE_SLAB)) return ARCH;
            if (off.is(Items.STONE_BUTTON)) return SHAFT;
            return off.is(Items.STICK) ? CUSTOM : null;
        }
    }
    private record Preview(Shape shape, Direction face, ItemStack held, Map<BlockPos, BlockState> blocks, long deadline) {}
    private final List<BlockPos> custom = new ArrayList<>();
    private BlockPos origin;
    private Direction normal;
    private Preview preview;
    private boolean cutting;

    boolean cutting() { return cutting; }

    private void trace(ServerPlayer player, BlockPos start, Direction face) {
        if (face.getAxis().isVertical()) return;
        preview = null;
        if (origin == null || face != normal || !start.closerThan(origin, 6) || start.equals(origin)) {
            origin = start;
            normal = face;
            custom.clear();
        }
        var delta = start.subtract(origin);
        if (delta.getX() * face.getStepX() + delta.getZ() * face.getStepZ() != 0) return;
        var offset = new BlockPos(delta.getX() * face.getStepZ() - delta.getZ() * face.getStepX(), delta.getY(), 0);
        if (!custom.remove(offset) && custom.size() < 16) custom.add(offset);
        player.getPersistentData().putLongArray(SAVED, custom.stream().mapToLong(BlockPos::asLong).toArray());
        tell(player, "Cut saved: " + custom.size() + " blocks. Mark the first block again to reset.");
    }

    private List<BlockPos> offsets(Shape shape) {
        if (shape == Shape.CUSTOM) return custom;
        var offsets = new ArrayList<BlockPos>();
        for (int row = 0; row < 5; row++) {
            if (shape == Shape.STAIRS) {
                for (int height = 0; height < 3; height++) offsets.add(new BlockPos(0, row + height, row));
            } else {
                for (int width = -2; width <= 2; width++) {
                    int radius = width * width + (row - 2) * (row - 2);
                    if (shape == Shape.ARCH ? row < 4 || Math.abs(width) < 2 : radius <= 5)
                        offsets.add(new BlockPos(width, shape == Shape.ARCH ? row : row - 2, 0));
                }
            }
        }
        return offsets;
    }

    void use(ServerPlayer player, BlockPos start, Direction face, Shape shape) {
        if (cutting || !permits(player, CADENCE, shape.minimum, start, true)) return;
        if (shape == Shape.CUSTOM && player.isShiftKeyDown()) { trace(player, start, face); return; }
        if (shape == Shape.CUSTOM && origin == null && custom.isEmpty()) {
            for (long saved : player.getPersistentData().getLongArray(SAVED)) {
                var offset = BlockPos.of(saved);
                if (custom.size() < 16 && offset.getZ() == 0 && offset.closerThan(BlockPos.ZERO, 6)) custom.add(offset);
            }
        }
        if (face.getAxis().isVertical() && shape != Shape.SHAFT) { tell(player, "Aim at a wall."); return; }
        var level = player.serverLevel();
        var held = player.getMainHandItem();
        var tool = ToolStack.from(held);
        var up = face.getAxis().isVertical() ? player.getDirection() : Direction.UP;
        var right = face.getAxis().isVertical() ? up.getClockWise() : face.getCounterClockWise();
        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        for (var offset : offsets(shape)) {
            var pos = start.relative(right, offset.getX()).relative(up, offset.getY()).relative(face.getOpposite(), offset.getZ());
            if (!permits(player, CADENCE, shape.minimum, pos, true)) return;
            var state = level.getBlockState(pos);
            if (state.isAir()) continue;
            if (state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0 || !state.canHarvestBlock(level, pos, player)
                    || !IsEffectiveToolHook.isEffective(tool, state)) { tell(player, "The cut crosses a block this tool cannot mine."); return; }
            blocks.put(pos, state);
        }
        if (blocks.isEmpty()) return;
        if (preview == null || preview.shape != shape || preview.face != face || preview.deadline < level.getGameTime()
                || preview.held != held || !preview.blocks.equals(blocks)) {
            preview = new Preview(shape, face, held, blocks, level.getGameTime() + 100);
            blocks.keySet().forEach(pos -> level.sendParticles(player, ParticleTypes.END_ROD, true, pos.getX() + .5 + face.getStepX() * .55,
                    pos.getY() + .5 + face.getStepY() * .55, pos.getZ() + .5 + face.getStepZ() * .55, 4, .15, .15, .15, 0));
            tell(player, "Cut " + blocks.size() + " blocks for normal durability? Repeat within 5 seconds.");
            return;
        }
        preview = null;
        cutting = true;
        try {
            player.swing(InteractionHand.MAIN_HAND, true);
            for (var entry : blocks.entrySet()) {
                var pos = entry.getKey();
                if (tool.isBroken() || held != player.getMainHandItem() || !permits(player, CADENCE, shape.minimum, pos, true)
                        || level.getBlockState(pos) != entry.getValue()) break;
                var context = new ToolHarvestContext(level, player, entry.getValue(), pos, face, true, true);
                if (!ToolHarvestLogic.breakExtraBlock(tool, held, context)) break;
            }
        } finally { cutting = false; }
    }
}
