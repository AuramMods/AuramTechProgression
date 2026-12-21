package art.arcane.auramtechprogression.compat.networking;

import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import net.minecraft.server.level.ServerPlayer;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;

final class Restock {
    private Future<ICraftingPlan> calculation;
    private long retry;

    boolean update(ServerPlayer player, IGrid grid, AEKey key, long count) {
        var crafting = grid.getCraftingService();
        long now = player.level().getGameTime();
        if (count <= 0 || crafting.isRequesting(key)) {
            cancel();
            return false;
        }
        if (calculation == null) {
            if (now < retry || !crafting.isCraftable(key)) return false;
            var source = IActionSource.ofMachine(grid::getPivot);
            calculation = crafting.beginCraftingCalculation(player.level(), () -> source, key, count, CalculationStrategy.REPORT_MISSING_ITEMS);
        }
        if (!calculation.isDone()) return false;
        var pending = calculation;
        calculation = null;
        retry = now + 100;
        if (pending.isCancelled()) return false;
        try {
            var plan = pending.get();
            if (!plan.simulation() && plan.finalOutput().what().equals(key) && plan.finalOutput().amount() <= count
                    && crafting.submitJob(plan, null, null, false, IActionSource.empty()).successful()) return true;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException failed) {
            NetworkingTools.say(player, "Could not calculate this pattern. Check the crafting CPU.");
        }
        return false;
    }

    void cancel() {
        if (calculation != null) calculation.cancel(false);
        calculation = null;
    }
}
