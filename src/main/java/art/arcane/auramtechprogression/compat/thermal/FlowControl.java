package art.arcane.auramtechprogression.compat.thermal;

import cofh.thermal.dynamics.api.grid.IDuct;
import cofh.thermal.dynamics.attachment.IAttachment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;

import java.util.Map;
import java.util.WeakHashMap;

import static art.arcane.auramtechprogression.compat.field.FieldActions.tell;
import static art.arcane.auramtechprogression.compat.thermal.ThermodynamicsAdaptations.*;
import static art.arcane.auramtechprogression.compat.thermal.ThermodynamicsAdaptations.Perk.PUMP;
import static art.arcane.auramtechprogression.compat.thermal.ThermodynamicsProgress.operator;
import static net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER;
import static net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

public final class FlowControl {
    private record Port(BlockEntity tank, Direction side) {
        IFluidHandler handler(ServerPlayer player, int minimum) {
            if (tank == null || tank.isRemoved() || tank.getLevel() != player.level() || tank instanceof IDuct<?, ?>
                    || !permits(player, PUMP, minimum, tank.getBlockPos(), true) || player.level().getBlockEntity(tank.getBlockPos()) != tank) return null;
            return tank.getCapability(FLUID_HANDLER, side).resolve().orElse(null);
        }
    }
    private static final Map<IAttachment, Long> PAUSED = new WeakHashMap<>();
    private Port drum;
    private Port second;

    public static boolean reversed(IAttachment servo) {
        var expiry = PAUSED.get(servo);
        if (expiry == null) return false;
        var player = operator(servo.world().getBlockEntity(servo.pos()));
        if (player != null && expiry > servo.world().getGameTime() && permits(player, PUMP, 1, servo.pos(), true)) return true;
        PAUSED.remove(servo);
        return false;
    }

    void use(ServerPlayer player, BlockPos pos, Direction face) {
        if (!permits(player, PUMP, 1, pos, true)) return;
        var level = player.level();
        var block = level.getBlockEntity(pos);
        boolean sneak = player.isShiftKeyDown();
        if (!(block instanceof IDuct<?, ?> duct)) {
            var port = new Port(block, face);
            if (port.handler(player, sneak ? 3 : 2) == null) return;
            if (sneak) second = port;
            else drum = port;
            tell(player, sneak ? "Second supply selected." : "Flush drum selected.");
            return;
        }
        if (operator(block) != player || !(duct.getGrid() instanceof IFluidHandler grid)) return;
        IAttachment servo = null;
        for (var side : Direction.values()) {
            var candidate = duct.getAttachment(side);
            var tag = candidate.serializeNBT().getString("Type");
            if (!tag.equals("servo") && !tag.equals("turbo_servo")) continue;
            if (side == face) { servo = candidate; break; }
            if (servo != null) { tell(player, "Aim at a single Servo."); return; }
            servo = candidate;
        }
        if (servo == null) return;
        if (!sneak && PAUSED.remove(servo) != null) { tell(player, "Servo resumed."); return; }
        var nodes = duct.getGrid().getNodes();
        if (nodes.isEmpty() || nodes.size() > 32 || nodes.keySet().stream().anyMatch(node -> !permits(player, PUMP, 1, node, true)
                || operator(level.getBlockEntity(node)) != player)) return;
        var supply = pos.relative(servo.side());
        if (!permits(player, PUMP, 1, supply, true)) return;
        var tank = level.getBlockEntity(supply);
        var destination = new Port(tank, servo.side().getOpposite()).handler(player, 1);
        if (destination == null) return;
        var filter = servo.wrapExternalCapability(FLUID_HANDLER, tank.getCapability(FLUID_HANDLER, servo.side().getOpposite())).resolve().orElse(null);
        if (filter == null) return;
        int moved = 0;
        if (sneak) {
            var output = drum == null ? null : drum.handler(player, 2);
            if (output == null || drum.tank == tank || !permits(player, PUMP, 2, pos, true)) return;
            var held = grid.drain(8000, SIMULATE);
            if (!held.isEmpty() && filter.isFluidValid(0, held)) moved = FluidUtil.tryFluidTransfer(output, grid, held, true).getAmount();
            var next = second == null ? null : second.handler(player, 3);
            if (next != null && second.tank != drum.tank && second.tank != tank && grid.getFluidInTank(0).isEmpty()
                    && permits(player, PUMP, 3, pos, true)) {
                var candidate = next.drain(1000, SIMULATE);
                if (!candidate.isEmpty() && filter.isFluidValid(0, candidate)) moved += FluidUtil.tryFluidTransfer(grid, next, candidate, true).getAmount();
            }
        } else {
            outer: for (var node : nodes.keySet()) {
                if (!(level.getBlockEntity(node) instanceof IDuct<?, ?> source)) continue;
                for (var side : Direction.values()) {
                    var other = node.relative(side);
                    if (other.equals(supply) || !source.getConnectionType(side).allowBlockConnection()
                            || !permits(player, PUMP, 1, other, true) || !source.getAttachment(side).getItem().isEmpty()) continue;
                    var port = new Port(level.getBlockEntity(other), side.getOpposite()).handler(player, 1);
                    if (port == null || port == destination) continue;
                    var candidate = port.drain(1000, SIMULATE);
                    if (candidate.isEmpty() || !filter.isFluidValid(0, candidate)) continue;
                    moved = FluidUtil.tryFluidTransfer(destination, port, candidate, true).getAmount();
                    if (moved > 0) break outer;
                }
            }
        }
        if (moved > 0) PAUSED.put(servo, level.getGameTime() + 1200);
        tell(player, "Moved " + moved + " mB." + (moved > 0 ? " Servo paused for one minute." : ""));
    }
}
