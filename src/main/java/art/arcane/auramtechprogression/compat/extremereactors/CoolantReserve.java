package art.arcane.auramtechprogression.compat.extremereactors;

import art.arcane.auramtechprogression.compat.extremereactors.ExtremismAdaptations.Perk;
import art.arcane.auramtechprogression.compat.extremereactors.PlantControls.Link;
import it.zerono.mods.extremereactors.gamecontent.multiblock.fluidizer.MultiblockFluidizer;
import it.zerono.mods.zerocore.lib.fluid.FluidTank;
import it.zerono.mods.zerocore.lib.fluid.handler.FluidHandlerForwarder;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class CoolantReserve {
    private static final Map<ServerPlayer, CoolantReserve> reserves = new WeakHashMap<>();
    private static final Map<MultiblockFluidizer, FluidStack> batches = new WeakHashMap<>();
    private final Link<MultiblockFluidizer> link;
    private final FluidStack held;
    private final List<Branch> branches = new ArrayList<>();

    private CoolantReserve(Link<MultiblockFluidizer> link, FluidStack batch) {
        this.link = link;
        held = batch.copy();
    }

    private static final class Branch {
        final BlockEntity part;
        final Direction face;
        int previous;
        boolean isolated;

        Branch(BlockEntity part, Direction face) {
            this.part = part;
            this.face = face;
        }

        IFluidHandler tank() {
            return part.getCapability(ForgeCapabilities.FLUID_HANDLER, face).orElse(null);
        }
    }

    public static void produced(MultiblockFluidizer machine, FluidTank tank, int amount) {
        batches.put(machine, new FluidStack(tank.getFluid(), amount));
    }

    public static IFluidHandler protect(MultiblockFluidizer machine, IFluidHandler original, FluidTank output) {
        return new ProtectedOutput(original, output) {
            private int allowed(int amount) {
                if (reserves.isEmpty()) return amount;
                var player = ExtremismProgress.operator(machine);
                var plan = reserves.get(player);
                if (plan == null || plan.link.machine() != machine || plan.link.rank(player, Perk.MIXING) == 0) return amount;
                var fluid = getFluidInTank(0);
                return fluid.isFluidEqual(plan.held) ? Math.min(amount, Math.max(0, fluid.getAmount() - plan.held.getAmount())) : amount;
            }

            @Override
            public FluidStack drain(int amount, FluidAction action) {
                int limit = allowed(amount);
                return limit <= 0 ? FluidStack.EMPTY : super.drain(limit, action);
            }

            @Override
            public FluidStack drain(FluidStack fluid, FluidAction action) {
                int limit = allowed(fluid.getAmount());
                return limit <= 0 ? FluidStack.EMPTY : super.drain(new FluidStack(fluid, limit), action);
            }
        };
    }

    private static class ProtectedOutput extends FluidHandlerForwarder {
        private final FluidTank raw;

        ProtectedOutput(IFluidHandler original, FluidTank raw) {
            super(original);
            this.raw = raw;
        }
    }

    static boolean tap(ServerPlayer player, BlockEntity part, Direction face) {
        if (!PlantControls.permitted(player, part, Perk.MIXING)) return false;
        var plan = reserves.get(player);
        if (PlantControls.controller(part) instanceof MultiblockFluidizer machine) {
            var link = new Link<>(part, machine);
            if (link.rank(player, Perk.MIXING) == 0) return false;
            var batch = batches.get(machine);
            if (plan != null && plan.link.machine() == machine) {
                clear(player);
                PlantControls.say(player, "Reserve released.");
            } else if (batch == null || !machine.getFluidHandler().getFluidInTank(0).containsFluid(batch)) {
                PlantControls.say(player, "Finish a batch and leave it in the tank first.");
            } else {
                reserves.put(player, new CoolantReserve(link, batch));
                PlantControls.say(player, "Holding " + batch.getAmount() + " mB for emergencies.");
            }
            return true;
        }
        if (plan == null || plan.link.rank(player, Perk.MIXING) < 2) return false;
        var branch = new Branch(part, face);
        var tank = branch.tank();
        if (tank == null || tank.getTanks() != 1 || !tank.isFluidValid(0, plan.held)) return false;
        if (plan.branches.removeIf(previous -> previous.part == part)) PlantControls.say(player, "Tank disconnected.");
        else if (plan.branches.size() < plan.link.rank(player, Perk.MIXING) - 1) {
            branch.previous = tank.getFluidInTank(0).getAmount();
            plan.branches.add(branch);
            PlantControls.say(player, "Linked coolant tank.");
        } else PlantControls.say(player, "Disconnect a tank first.");
        return true;
    }

    static void clear(ServerPlayer player) {
        reserves.remove(player);
    }

    static void tick(ServerPlayer player) {
        var plan = reserves.get(player);
        if (plan == null) return;
        int rank = plan.link.rank(player, Perk.MIXING);
        if (rank == 0) {
            clear(player);
            return;
        }
        plan.branches.removeIf(branch -> !PlantControls.permitted(player, branch.part, Perk.MIXING));
        while (plan.branches.size() >= rank) plan.branches.remove(plan.branches.size() - 1);
        for (var branch : plan.branches) {
            var tank = branch.tank();
            if (branch.isolated || tank == null || tank.getTanks() != 1) continue;
            int amount = tank.getFluidInTank(0).getAmount();
            int capacity = tank.getTankCapacity(0);
            if (rank >= 3 && capacity > 0 && (branch.previous - amount) * 4L >= capacity) {
                branch.isolated = true;
                PlantControls.say(player, "Fast coolant loss at " + branch.part.getBlockPos().toShortString() + ". Reserve feed closed.");
                continue;
            }
            branch.previous = amount;
            if (4L * amount >= capacity) continue;
            if (!(plan.link.machine().getFluidHandler() instanceof ProtectedOutput handler)) continue;
            var output = handler.raw;
            var offer = output.drain(plan.held.copy(), FluidAction.SIMULATE);
            int accepted = tank.fill(offer, FluidAction.SIMULATE);
            if (accepted <= 0) continue;
            var sent = output.drain(new FluidStack(offer, accepted), FluidAction.EXECUTE);
            int delivered = tank.fill(sent.copy(), FluidAction.EXECUTE);
            if (delivered < sent.getAmount()) output.fill(new FluidStack(sent, sent.getAmount() - delivered), FluidAction.EXECUTE);
            branch.previous += delivered;
            plan.held.shrink(delivered);
            if (plan.held.isEmpty()) {
                clear(player);
                PlantControls.say(player, "Coolant reserve delivered.");
                return;
            }
        }
    }
}
