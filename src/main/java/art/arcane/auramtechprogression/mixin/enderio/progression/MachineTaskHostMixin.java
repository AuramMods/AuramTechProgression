package art.arcane.auramtechprogression.mixin.enderio.progression;

import art.arcane.auramtechprogression.compat.enderio.EnderProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Supplier;

@Pseudo
@Mixin(targets = "com.enderio.enderio.foundation.task.host.MachineTaskHost", remap = false)
abstract class MachineTaskHostMixin {
    @Unique private BlockEntity auram$machine;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void auram$bindMachine(@Coerce Object machine, Supplier<Boolean> canAccept, CallbackInfo ci) {
        auram$machine = (BlockEntity) machine;
    }

    @WrapOperation(method = "tick()V", at = @At(value = "INVOKE",
            target = "Lcom/enderio/enderio/foundation/task/MachineTask;tick()V"))
    private void auram$tickJob(@Coerce Object task, Operation<Void> original) {
        if (task instanceof EnderProgress.RecipeJob recipe) recipe.auram$setMachine(auram$machine);
        original.call(task);
    }
}
