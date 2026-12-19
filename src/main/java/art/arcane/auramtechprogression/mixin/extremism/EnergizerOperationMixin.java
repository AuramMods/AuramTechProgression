package art.arcane.auramtechprogression.mixin.extremism;

import art.arcane.auramtechprogression.compat.extremereactors.ExtremismProgress;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.zerono.mods.extremereactors.gamecontent.multiblock.energizer.MultiBlockEnergizer;
import it.zerono.mods.zerocore.lib.data.WideAmount;
import it.zerono.mods.zerocore.lib.data.stack.OperationMode;
import it.zerono.mods.zerocore.lib.energy.EnergySystem;
import it.zerono.mods.zerocore.lib.energy.WideEnergyBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = MultiBlockEnergizer.class, remap = false)
public abstract class EnergizerOperationMixin {
    @ModifyReturnValue(method = "insertEnergy", at = @At("RETURN"))
    private WideAmount auram$stored(WideAmount accepted, EnergySystem system, WideAmount request, OperationMode mode) {
        if (mode.execute() && !accepted.isZero()) ExtremismProgress.machineWork(ExtremismProgress.operator(this),
                "energizer/stored", 14, "storage", 1, 16);
        return accepted;
    }

    @ModifyReturnValue(method = "extractEnergy", at = @At("RETURN"))
    private WideAmount auram$delivered(WideAmount accepted, EnergySystem system, WideAmount request, OperationMode mode) {
        if (mode.execute() && !accepted.isZero()) auram$delivery();
        return accepted;
    }

    @WrapOperation(method = "distributeEnergyEqually()V", at = @At(value = "INVOKE",
            target = "Lit/zerono/mods/zerocore/lib/energy/WideEnergyBuffer;shrink(Lit/zerono/mods/zerocore/lib/data/WideAmount;)Lit/zerono/mods/zerocore/lib/energy/WideEnergyBuffer;"))
    private WideEnergyBuffer auram$activeTransfer(WideEnergyBuffer buffer, WideAmount accepted,
                                                Operation<WideEnergyBuffer> original) {
        var result = original.call(buffer, accepted);
        if (!accepted.isZero()) auram$delivery();
        return result;
    }

    private void auram$delivery() {
        ExtremismProgress.machineWork(ExtremismProgress.operator(this), "energizer/delivered", 16, "delivery", 1, 16);
    }
}
