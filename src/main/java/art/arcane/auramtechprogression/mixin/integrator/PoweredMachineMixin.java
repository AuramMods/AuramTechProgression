package art.arcane.auramtechprogression.mixin.integrator;

import art.arcane.auramtechprogression.compat.integrator.IntegratorMachines;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.cyclops.integrateddynamics.core.blockentity.BlockEntityMechanicalMachine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BlockEntityMechanicalMachine.class, remap = false)
abstract class PoweredMachineMixin {
    @WrapOperation(method = "canWork", at = @At(value = "INVOKE",
            target = "Lorg/cyclops/integrateddynamics/core/blockentity/BlockEntityMechanicalMachine;getEnergyConsumptionRate()I"))
    private int auram$canPay(BlockEntityMechanicalMachine<?, ?> machine, Operation<Integer> original) {
        return IntegratorMachines.poweredEnergy(machine, original.call(machine));
    }

    @ModifyReturnValue(method = "getMaxProgress", at = @At("RETURN"))
    private int auram$duration(int duration) {
        return IntegratorMachines.poweredDuration((BlockEntityMechanicalMachine<?, ?>) (Object) this, duration);
    }
}
