package art.arcane.auramtechprogression.mixin.extremism;

import art.arcane.auramtechprogression.compat.extremereactors.ExtremismProgress;
import art.arcane.auramtechprogression.compat.extremereactors.Freewheel;
import it.zerono.mods.extremereactors.gamecontent.multiblock.turbine.TurbineData;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.zerono.mods.extremereactors.gamecontent.multiblock.common.IFluidContainer;
import it.zerono.mods.extremereactors.gamecontent.multiblock.common.variant.IMultiblockFluidGeneratorVariant;
import it.zerono.mods.extremereactors.gamecontent.multiblock.turbine.ITurbineReader;
import it.zerono.mods.extremereactors.gamecontent.multiblock.turbine.TurbineLogic;
import it.zerono.mods.extremereactors.gamecontent.multiblock.turbine.variant.TurbineVariant;
import it.zerono.mods.zerocore.lib.energy.WideEnergyBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = TurbineLogic.class, remap = false)
public abstract class TurbineOperationMixin {
    @Shadow @Final private ITurbineReader _turbine;
    @Shadow @Final private WideEnergyBuffer _energyBuffer;
    @Shadow @Final private TurbineData _data;

    @WrapOperation(method = "update", at = @At(value = "INVOKE", target =
            "Lit/zerono/mods/extremereactors/gamecontent/multiblock/turbine/TurbineData;isInductorEngaged()Z"))
    private boolean auram$coast(TurbineData data, Operation<Boolean> original) {
        return !Freewheel.coast(_turbine, _data, _energyBuffer) && original.call(data);
    }

    @WrapMethod(method = "generateEnergy")
    private void auram$induction(double energy, Operation<Void> original) {
        var player = ExtremismProgress.operator(_turbine);
        if (player == null) {
            original.call(energy);
            return;
        }
        var before = _energyBuffer.getEnergyStored();
        original.call(energy);
        if (_energyBuffer.getEnergyStored().compareTo(before) <= 0 || !_turbine.isMachineActive()) return;
        ExtremismProgress.machineWork(player, "turbine/power", 19, "induction", 1, 22);
        String variant = _turbine.getVariant() == TurbineVariant.Reinforced ? "reinforced" : "basic";
        ExtremismProgress.machineWork(player, "turbine/" + variant, 12, "turbine_variant", 0, 0);
    }

    @WrapOperation(method = "update", at = @At(value = "INVOKE", target =
            "Lit/zerono/mods/extremereactors/gamecontent/multiblock/common/IFluidContainer;onCondensation(IZLit/zerono/mods/extremereactors/gamecontent/multiblock/common/variant/IMultiblockFluidGeneratorVariant;)I"))
    private int auram$condense(IFluidContainer tank, int amount, boolean ventAll, IMultiblockFluidGeneratorVariant variant,
                              Operation<Integer> original) {
        int steam = tank.getGasAmount();
        int liquid = tank.getLiquidAmount();
        int result = original.call(tank, amount, ventAll, variant);
        if (tank.getGasAmount() < steam) {
            var player = ExtremismProgress.operator(_turbine);
            ExtremismProgress.machineWork(player, "turbine/steam", 14, "rotor", 1, 20);
            if (tank.getLiquidAmount() > liquid) {
                ExtremismProgress.machineWork(player, "turbine/condensate", 16, "condensate", 1, 18);
            }
        }
        return result;
    }
}
