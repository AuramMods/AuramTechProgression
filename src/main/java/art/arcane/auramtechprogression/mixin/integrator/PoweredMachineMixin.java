package art.arcane.auramtechprogression.mixin.integrator;

import art.arcane.auramtechprogression.compat.integrator.BatchPromise;
import art.arcane.auramtechprogression.compat.integrator.VariableLens;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.cyclops.integrateddynamics.core.blockentity.BlockEntityMechanicalMachine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BlockEntityMechanicalMachine.Ticker.class, remap = false)
abstract class PoweredMachineMixin {
    @WrapOperation(method = "update(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lorg/cyclops/integrateddynamics/core/blockentity/BlockEntityMechanicalMachine;)V",
            at = @At(value = "INVOKE", target = "Lorg/cyclops/integrateddynamics/core/blockentity/BlockEntityMechanicalMachine;canWork()Z"))
    private boolean auram$work(BlockEntityMechanicalMachine<?, ?> machine, Operation<Boolean> original) {
        boolean allowed = original.call(machine);
        if (machine.getLevel().isClientSide()) return allowed;
        VariableLens.power(machine, allowed);
        return BatchPromise.canRun(machine, allowed);
    }
}
