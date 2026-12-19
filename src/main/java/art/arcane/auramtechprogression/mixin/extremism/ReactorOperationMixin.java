package art.arcane.auramtechprogression.mixin.extremism;

import art.arcane.auramtechprogression.compat.extremereactors.ExtremismAdaptations;
import art.arcane.auramtechprogression.compat.extremereactors.ExtremismProgress;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.zerono.mods.extremereactors.api.reactor.Reactant;
import it.zerono.mods.extremereactors.gamecontent.multiblock.common.IFluidContainer;
import it.zerono.mods.extremereactors.gamecontent.multiblock.common.variant.IMultiblockFluidGeneratorVariant;
import it.zerono.mods.extremereactors.gamecontent.multiblock.reactor.IFuelContainer;
import it.zerono.mods.extremereactors.gamecontent.multiblock.reactor.IReactorMachine;
import it.zerono.mods.extremereactors.gamecontent.multiblock.reactor.ReactorLogic;
import it.zerono.mods.extremereactors.gamecontent.multiblock.reactor.variant.ReactorVariant;
import it.zerono.mods.zerocore.lib.energy.WideEnergyBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ReactorLogic.class, remap = false)
public abstract class ReactorOperationMixin {
    @Shadow @Final private IReactorMachine _reactor;
    @Shadow @Final private WideEnergyBuffer _energyBuffer;

    @ModifyExpressionValue(method = "radiate", at = @At(value = "INVOKE",
            target = "Ljava/lang/Double;floatValue()F"))
    private float auram$fuelMultiplier(float multiplier) {
        var player = ExtremismProgress.operator(_reactor);
        int reduction = ExtremismAdaptations.benefit(player, ExtremismAdaptations.Perk.METERING);
        return multiplier * (1.0f - reduction / 100.0f);
    }

    @WrapOperation(method = "radiate", at = @At(value = "INVOKE",
            target = "Lit/zerono/mods/extremereactors/gamecontent/multiblock/reactor/IFuelContainer;onIrradiation(F)V"))
    private void auram$burn(IFuelContainer fuel, float requested, Operation<Void> original) {
        var player = ExtremismProgress.operator(_reactor);
        if (player == null) {
            original.call(fuel, requested);
            return;
        }
        int before = fuel.getFuelAmount();
        var reactant = fuel.getFuel();
        original.call(fuel, requested);
        if (fuel.getFuelAmount() >= before) return;
        ExtremismProgress.machineWork(player, "reactor/burn", 14, "irradiation", 1, 22);
        reactant.map(Reactant::getName).ifPresent(name ->
                ExtremismProgress.machineWork(player, "reactor/fuel_" + name, 9, "fuel_type", 0, 0));
    }

    @WrapMethod(method = "generateEnergy")
    private void auram$passiveGeneration(double energy, Operation<Void> original) {
        var player = ExtremismProgress.operator(_reactor);
        if (player == null) {
            original.call(energy);
            return;
        }
        int bonus = ExtremismAdaptations.benefit(player, ExtremismAdaptations.Perk.WINDING);
        var before = _energyBuffer.getEnergyStored();
        original.call(energy * (1.0 + bonus / 100.0));
        if (_energyBuffer.getEnergyStored().compareTo(before) <= 0 || !_reactor.isMachineActive()) return;
        ExtremismProgress.machineWork(player, "reactor/passive", 18, "passive_power", 1, 22);
        String variant = _reactor.getVariant() == ReactorVariant.Reinforced ? "reinforced" : "basic";
        ExtremismProgress.machineWork(player, "reactor/" + variant + "_passive", 12, "reactor_variant", 0, 0);
    }

    @WrapOperation(method = "transferHeatBetweenReactorAndCoolant", at = @At(value = "INVOKE", target =
            "Lit/zerono/mods/extremereactors/gamecontent/multiblock/common/IFluidContainer;onAbsorbHeat(DLit/zerono/mods/extremereactors/gamecontent/multiblock/common/variant/IMultiblockFluidGeneratorVariant;)D"))
    private double auram$steam(IFluidContainer tank, double heat, IMultiblockFluidGeneratorVariant variant,
                               Operation<Double> original) {
        int before = tank.getGasAmount();
        double remainder = original.call(tank, heat, variant);
        if (tank.getGasAmount() > before && _reactor.isMachineActive()) {
            ExtremismProgress.machineWork(ExtremismProgress.operator(_reactor), "reactor/steam", 19, "steam", 1, 22);
        }
        return remainder;
    }
}
