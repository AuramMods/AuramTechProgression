package art.arcane.auramtechprogression.mixin.storagous;

import art.arcane.auramtechprogression.compat.storagous.StoragousProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.refinedmods.refinedstorage.api.autocrafting.ICraftingPatternContainer;
import com.refinedmods.refinedstorage.apiimpl.autocrafting.task.v6.node.CraftingNode;
import com.refinedmods.refinedstorage.apiimpl.autocrafting.task.v6.node.Node;
import com.refinedmods.refinedstorage.apiimpl.autocrafting.task.v6.node.NodeListener;
import com.refinedmods.refinedstorage.apiimpl.network.node.NetworkNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = CraftingNode.class, remap = false)
abstract class CraftingStepMixin {
    @WrapOperation(method = "update", at = @At(value = "INVOKE",
            target = "Lcom/refinedmods/refinedstorage/apiimpl/autocrafting/task/v6/node/NodeListener;onSingleDone(Lcom/refinedmods/refinedstorage/apiimpl/autocrafting/task/v6/node/Node;)V"))
    private void auram$completedCraft(NodeListener listener, Node step, Operation<Void> original,
                                     @Local ICraftingPatternContainer container) {
        original.call(listener, step);
        if (container instanceof NetworkNode device) {
            var player = StoragousProgress.owner(device);
            StoragousProgress.work(player, "craft/execute", 16, "autocrafting", 1, 24);
        }
    }
}
