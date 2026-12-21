package art.arcane.auramtechprogression.mixin.extremism;

import art.arcane.auramtechprogression.compat.extremereactors.ExtremismProgress;
import art.arcane.auramtechprogression.compat.extremereactors.IslandGrid;
import it.zerono.mods.zerocore.base.multiblock.part.io.power.IPowerPort;
import it.zerono.mods.zerocore.lib.data.WideAmount;
import java.util.Collection;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.zerono.mods.extremereactors.api.reactor.Reactant;
import it.zerono.mods.extremereactors.api.reactor.ReactantType;
import it.zerono.mods.extremereactors.gamecontent.multiblock.reactor.FuelContainer;
import it.zerono.mods.extremereactors.gamecontent.multiblock.reactor.MultiblockReactor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.stream.Stream;

@Mixin(value = MultiblockReactor.class, remap = false)
public abstract class ReactorPortsMixin {
    @WrapOperation(method = "distributeEnergyEqually()V", at = @At(value = "INVOKE", target =
            "Lit/zerono/mods/extremereactors/gamecontent/multiblock/reactor/MultiblockReactor;distributeEnergyEqually(Lit/zerono/mods/zerocore/lib/data/WideAmount;Ljava/util/Collection;)Lit/zerono/mods/zerocore/lib/data/WideAmount;"))
    private WideAmount auram$critical(WideAmount amount, Collection<? extends IPowerPort> ports, Operation<WideAmount> original) {
        return IslandGrid.supply((MultiblockReactor) (Object) this, amount, ports, original);
    }

    @ModifyReturnValue(method = "refuelSolid", at = @At("RETURN"))
    private boolean auram$solidFuel(boolean accepted) {
        if (accepted) ExtremismProgress.machineWork(ExtremismProgress.operator(this),
                "reactor/solid_feed", 10, "refuel", 1, 18);
        return accepted;
    }

    @ModifyReturnValue(method = "refuelFluid", at = @At("RETURN"))
    private boolean auram$liquidFuel(boolean accepted) {
        if (accepted) ExtremismProgress.machineWork(ExtremismProgress.operator(this),
                "reactor/liquid_feed", 16, "refuel", 1, 18);
        return accepted;
    }

    @WrapOperation(method = "ejectReactant", at = @At(value = "INVOKE", target =
            "Lit/zerono/mods/extremereactors/gamecontent/multiblock/reactor/ReactantHelper;ejectReactant(Lit/zerono/mods/extremereactors/api/reactor/ReactantType;ZLit/zerono/mods/extremereactors/gamecontent/multiblock/reactor/FuelContainer;ZLjava/util/stream/Stream;)Z"))
    private boolean auram$eject(ReactantType type, boolean fluid, FuelContainer tank, boolean voidLeftover,
                               Stream<?> ports, Operation<Boolean> original) {
        var waste = type.isFuel() ? null : tank.getWaste().orElse(null);
        boolean accepted = original.call(type, fluid, tank, voidLeftover, ports);
        if (accepted && waste != null) auram$waste(waste, fluid);
        return accepted;
    }

    private void auram$waste(Reactant waste, boolean fluid) {
        var player = ExtremismProgress.operator(this);
        ExtremismProgress.machineWork(player, "reactor/waste_" + waste.getName(), 14, "waste", 1, 18);
        if (fluid) ExtremismProgress.machineWork(player, "reactor/liquid_waste", 14, "liquid_waste", 0, 0);
    }
}
