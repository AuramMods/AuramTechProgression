package art.arcane.auramtechprogression.mixin.enderio.progression;

import art.arcane.auramtechprogression.compat.enderio.EnderTools;
import art.arcane.auramtechprogression.compat.enderio.ObeliskFront;
import art.arcane.auramtechprogression.compat.enderio.EnderProgress;
import com.enderio.enderio.foundation.task.CraftingMachineTask;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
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

    @WrapOperation(method = "tick()V", at = @At(value = "INVOKE",
            target = "Lcom/enderio/enderio/foundation/task/CraftingMachineTask;makeProgress(I)I"))
    private int auram$weather(CraftingMachineTask<?, ?> task, int remaining, Operation<Integer> original) {
        if (ObeliskFront.local(auram$machine)) return ObeliskFront.progress(auram$machine, task.getRecipe());
        return original.call(task, remaining);
    }

    @Inject(method = "tick()V", cancellable = true, at = @At(value = "INVOKE",
            target = "Lcom/enderio/enderio/foundation/task/CraftingMachineTask;consumeInputs(Lcom/enderio/enderio/foundation/MachineRecipe;)V"))
    private void auram$inputs(CallbackInfo ci) {
        var recipe = ((CraftingMachineTask<?, ?>) (Object) this).getRecipe();
        if (ObeliskFront.local(auram$machine) && !ObeliskFront.launch(auram$machine, recipe)) ci.cancel();
        else EnderTools.record(auram$machine, recipe);
    }

    @Inject(method = "tick()V", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lcom/enderio/enderio/foundation/task/CraftingMachineTask;consumeInputs(Lcom/enderio/enderio/foundation/MachineRecipe;)V"))
    private void auram$finishedRecipe(CallbackInfo ci) {
        EnderProgress.completed(auram$machine, getRecipeId());
    }
}
