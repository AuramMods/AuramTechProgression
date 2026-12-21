package art.arcane.auramtechprogression.mixin.networking;

import appeng.api.networking.IGrid;
import appeng.api.storage.cells.StorageCell;
import appeng.blockentity.storage.IOPortBlockEntity;
import art.arcane.auramtechprogression.compat.networking.NetworkingProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = IOPortBlockEntity.class, remap = false)
abstract class IOPortWorkMixin {
    @WrapMethod(method = "transferContents")
    private long networking$migrated(IGrid grid, StorageCell cell, long budget, Operation<Long> original) {
        long remaining = original.call(grid, cell, budget);
        if (remaining < budget) {
            var port = (IOPortBlockEntity) (Object) this;
            NetworkingProgress.work(NetworkingProgress.owner(port.getMainNode().getNode()),
                    "cell/migrate", 13, "cell_transfer", 1, 22);
        }
        return remaining;
    }
}
