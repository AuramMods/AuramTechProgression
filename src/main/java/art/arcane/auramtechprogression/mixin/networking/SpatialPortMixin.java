package art.arcane.auramtechprogression.mixin.networking;

import appeng.blockentity.spatial.SpatialIOPortBlockEntity;
import art.arcane.auramtechprogression.compat.networking.NetworkingProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = SpatialIOPortBlockEntity.class, remap = false)
abstract class SpatialPortMixin {
    @WrapMethod(method = "transition")
    private void networking$completedTransition(Operation<Void> original) {
        var io = (SpatialIOPortBlockEntity) (Object) this;
        var player = NetworkingProgress.owner(io.getMainNode().getNode());
        var inventory = io.getInternalInventory();
        boolean prepared = player != null && !inventory.getStackInSlot(0).isEmpty()
                && inventory.getStackInSlot(1).isEmpty();
        original.call();
        if (prepared && !inventory.getStackInSlot(1).isEmpty() && inventory.getStackInSlot(0).isEmpty()) {
            NetworkingProgress.work(player, "spatial/transition", 20, "spatial", 2, 12);
        }
    }
}
