package art.arcane.auramtechprogression.mixin.storagous;

import art.arcane.auramtechprogression.compat.storagous.StoragousAdaptations;
import art.arcane.auramtechprogression.compat.storagous.StoragousProgress;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.refinedmods.refinedstorage.apiimpl.network.node.CrafterNetworkNode;
import com.refinedmods.refinedstorage.apiimpl.network.node.NetworkNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = CrafterNetworkNode.class, remap = false)
abstract class CrafterTimingMixin {
    @ModifyReturnValue(method = "getUpdateInterval", at = @At("RETURN"))
    private int auram$preparedCrafter(int ticks) {
        if (ticks <= 1) return ticks;
        var player = StoragousProgress.owner((NetworkNode) (Object) this);
        return StoragousAdaptations.shorter(ticks, StoragousAdaptations.benefit(player, StoragousAdaptations.Perk.CRAFTER));
    }
}
