package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.block.tile.IndustrialProcessingTile;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = IndustrialProcessingTile.class, remap = false)
abstract class ProcessingWorkMixin {
    @WrapOperation(method = "lambda$new$4", at = @At(value = "INVOKE", target = "Ljava/lang/Runnable;run()V"))
    private void auram$completedRecipe(Runnable result, Operation<Void> original) {
        original.call(result);
        IndustrialistProgress.processed((IndustrialProcessingTile<?>) (Object) this);
    }
}
