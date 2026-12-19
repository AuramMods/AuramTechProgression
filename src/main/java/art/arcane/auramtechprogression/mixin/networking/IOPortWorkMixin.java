package art.arcane.auramtechprogression.mixin.networking;

import appeng.api.networking.IGrid;
import appeng.api.storage.cells.StorageCell;
import appeng.blockentity.storage.IOPortBlockEntity;
import art.arcane.auramtechprogression.compat.networking.NetworkingAdaptations;
import art.arcane.auramtechprogression.compat.networking.NetworkingProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = IOPortBlockEntity.class, remap = false)
abstract class IOPortWorkMixin {
    @ModifyVariable(method = "tickingRequest", name = "itemsToMove", at = @At(value = "INVOKE",
            target = "Lappeng/api/networking/IManagedGridNode;getGrid()Lappeng/api/networking/IGrid;"))
    private long networking$migrationBudget(long items) {
        var port = (IOPortBlockEntity) (Object) this;
        var operator = NetworkingProgress.owner(port.getMainNode().getNode());
        int bonus = NetworkingAdaptations.benefit(operator, NetworkingAdaptations.Perk.MIGRATE);
        return items + items * bonus / 100;
    }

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
