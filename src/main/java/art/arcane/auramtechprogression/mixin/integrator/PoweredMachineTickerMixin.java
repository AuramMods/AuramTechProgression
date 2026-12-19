package art.arcane.auramtechprogression.mixin.integrator;

import art.arcane.auramtechprogression.compat.integrator.IntegratorMachines;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.item.crafting.Recipe;
import org.cyclops.integrateddynamics.core.blockentity.BlockEntityMechanicalMachine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BlockEntityMechanicalMachine.Ticker.class, remap = false)
abstract class PoweredMachineTickerMixin {
    @WrapOperation(method = "update(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lorg/cyclops/integrateddynamics/core/blockentity/BlockEntityMechanicalMachine;)V",
            at = @At(value = "INVOKE", target = "Lorg/cyclops/integrateddynamics/core/blockentity/BlockEntityMechanicalMachine;getEnergyConsumptionRate()I"))
    private int auram$power(BlockEntityMechanicalMachine<?, ?> machine, Operation<Integer> original) {
        return IntegratorMachines.poweredEnergy(machine, original.call(machine));
    }

    @WrapOperation(method = "update(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lorg/cyclops/integrateddynamics/core/blockentity/BlockEntityMechanicalMachine;)V",
            at = @At(value = "INVOKE", target = "Lorg/cyclops/integrateddynamics/core/blockentity/BlockEntityMechanicalMachine;finalizeRecipe(Lnet/minecraft/world/item/crafting/Recipe;Z)Z"))
    private boolean auram$finish(BlockEntityMechanicalMachine<?, ?> machine, Recipe<?> recipe, boolean simulate, Operation<Boolean> original) {
        var player = simulate ? null : IntegratorMachines.poweredContributor(machine);
        boolean done = original.call(machine, recipe, simulate);
        if (!simulate && done) IntegratorMachines.poweredFinished(machine, player);
        return done;
    }
}
