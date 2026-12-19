package art.arcane.auramtechprogression.mixin.storagous;

import art.arcane.auramtechprogression.compat.storagous.StoragousProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.refinedmods.refinedstorage.api.autocrafting.ICraftingPatternContainer;
import com.refinedmods.refinedstorage.apiimpl.autocrafting.task.v6.node.ProcessingNode;
import com.refinedmods.refinedstorage.apiimpl.network.node.NetworkNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ProcessingNode.class, remap = false)
abstract class ProcessingStepMixin {
    @WrapOperation(method = "update", at = @At(value = "INVOKE",
            target = "Lcom/refinedmods/refinedstorage/api/autocrafting/ICraftingPatternContainer;onUsedForProcessing()V"))
    private void auram$processingDispatched(ICraftingPatternContainer container, Operation<Void> original) {
        original.call(container);
        if (container instanceof NetworkNode crafter) {
            StoragousProgress.work(StoragousProgress.owner(crafter), "craft/dispatch", 14, "processing", 1, 20);
        }
    }
}
