package art.arcane.auramtechprogression.mixin.enderio.progression;

import art.arcane.auramtechprogression.compat.enderio.EnderAdaptations;
import art.arcane.auramtechprogression.compat.enderio.EnderProgress;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.enderio.enderio.foundation.task.CraftingMachineTask", remap = false)
abstract class CraftingMachineTaskMixin implements EnderProgress.RecipeJob {
    @Unique private BlockEntity auram$machine;
    @Shadow public abstract ResourceLocation getRecipeId();

    @Override
    public void auram$setMachine(BlockEntity machine) {
        auram$machine = machine;
    }

    @ModifyExpressionValue(method = "tick()V", at = @At(value = "INVOKE",
            target = "Lcom/enderio/enderio/foundation/task/CraftingMachineTask;getProgressRequired(Lcom/enderio/enderio/foundation/MachineRecipe;)I"))
    private int auram$adjustJobCost(int original) {
        return EnderAdaptations.adjustedCost(auram$machine, original);
    }

    @Inject(method = "tick()V", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lcom/enderio/enderio/foundation/task/CraftingMachineTask;consumeInputs(Lcom/enderio/enderio/foundation/MachineRecipe;)V"))
    private void auram$finishedRecipe(CallbackInfo ci) {
        EnderProgress.completed(auram$machine, getRecipeId());
    }
}
