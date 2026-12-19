package art.arcane.auramtechprogression.mixin.tomsstorage.progression;

import art.arcane.auramtechprogression.compat.accounting.AccountingProgress;
import com.tom.storagemod.tile.InventoryCableConnectorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = InventoryCableConnectorBlockEntity.class, remap = false)
abstract class InventoryLinkWorkMixin {
    @Inject(method = "getPointedAt", at = @At("RETURN"))
    private void auram$liveEndpoint(BlockPos pos, Direction face, CallbackInfoReturnable<LazyOptional<IItemHandler>> callback) {
        var endpoint = (InventoryCableConnectorBlockEntity) (Object) this;
        var result = callback.getReturnValue();
        if (endpoint.getBeaconLevel() >= 0 && !endpoint.isRemote() && endpoint.getChannel() != null
                && result != null && result.map(remote -> remote.getSlots() > 0).orElse(false)) {
            AccountingProgress.linkAvailable(endpoint);
        }
    }
}
