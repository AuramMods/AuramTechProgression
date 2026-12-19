package art.arcane.auramtechprogression.mixin.storagous;

import art.arcane.auramtechprogression.compat.storagous.StoragousAdaptations;
import art.arcane.auramtechprogression.compat.storagous.StoragousProgress;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.refinedmods.refinedstorage.apiimpl.network.node.ExporterNetworkNode;
import com.refinedmods.refinedstorage.apiimpl.network.node.ImporterNetworkNode;
import com.refinedmods.refinedstorage.apiimpl.network.node.NetworkNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = {ImporterNetworkNode.class, ExporterNetworkNode.class}, remap = false)
abstract class BusTimingMixin {
    @ModifyExpressionValue(method = "update", at = @At(value = "INVOKE",
            target = "Lcom/refinedmods/refinedstorage/inventory/item/UpgradeItemHandler;getSpeed()I"))
    private int auram$busCadence(int ticks) {
        if (ticks <= 1) return ticks;
        var player = StoragousProgress.owner((NetworkNode) (Object) this);
        return StoragousAdaptations.shorter(ticks, StoragousAdaptations.benefit(player, StoragousAdaptations.Perk.BUS));
    }
}
