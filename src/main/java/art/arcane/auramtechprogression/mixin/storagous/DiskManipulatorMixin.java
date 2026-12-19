package art.arcane.auramtechprogression.mixin.storagous;

import art.arcane.auramtechprogression.compat.storagous.StoragousAdaptations;
import art.arcane.auramtechprogression.compat.storagous.StoragousProgress;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.refinedmods.refinedstorage.api.network.INetwork;
import com.refinedmods.refinedstorage.api.storage.disk.IStorageDisk;
import com.refinedmods.refinedstorage.api.util.Action;
import com.refinedmods.refinedstorage.apiimpl.network.node.NetworkNode;
import com.refinedmods.refinedstorage.apiimpl.network.node.diskmanipulator.DiskManipulatorNetworkNode;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = DiskManipulatorNetworkNode.class, remap = false)
abstract class DiskManipulatorMixin {
    @ModifyExpressionValue(method = "update", at = @At(value = "INVOKE",
            target = "Lcom/refinedmods/refinedstorage/inventory/item/UpgradeItemHandler;getSpeed()I"))
    private int auram$serviceCadence(int ticks) {
        if (ticks <= 1) return ticks;
        var player = StoragousProgress.owner((NetworkNode) (Object) this);
        return StoragousAdaptations.shorter(ticks, StoragousAdaptations.benefit(player, StoragousAdaptations.Perk.DISK));
    }

    @WrapOperation(method = "insertItemIntoNetwork", at = @At(value = "INVOKE",
            target = "Lcom/refinedmods/refinedstorage/api/network/INetwork;insertItem(Lnet/minecraft/world/item/ItemStack;ILcom/refinedmods/refinedstorage/api/util/Action;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack auram$itemMovedToNetwork(INetwork network, ItemStack stack, int count, Action action, Operation<ItemStack> original) {
        var remainder = original.call(network, stack, count, action);
        if (action == Action.PERFORM && remainder.getCount() < count) StoragousProgress.disk((NetworkNode) (Object) this, "item");
        return remainder;
    }

    @WrapOperation(method = "insertFluidIntoNetwork", at = @At(value = "INVOKE",
            target = "Lcom/refinedmods/refinedstorage/api/network/INetwork;insertFluid(Lnet/minecraftforge/fluids/FluidStack;ILcom/refinedmods/refinedstorage/api/util/Action;)Lnet/minecraftforge/fluids/FluidStack;"))
    private FluidStack auram$fluidMovedToNetwork(INetwork network, FluidStack stack, int amount, Action action, Operation<FluidStack> original) {
        var remainder = original.call(network, stack, amount, action);
        if (action == Action.PERFORM && remainder.getAmount() < amount) StoragousProgress.disk((NetworkNode) (Object) this, "fluid");
        return remainder;
    }

    @WrapOperation(method = {"extractItemFromNetwork", "extractFluidFromNetwork"}, at = @At(value = "INVOKE",
            target = "Lcom/refinedmods/refinedstorage/api/storage/disk/IStorageDisk;insert(Ljava/lang/Object;ILcom/refinedmods/refinedstorage/api/util/Action;)Ljava/lang/Object;"))
    private Object auram$stockMovedToDisk(IStorageDisk<?> disk, Object stack, int amount, Action action, Operation<Object> original) {
        var remainder = original.call(disk, stack, amount, action);
        if (action == Action.PERFORM && remainder instanceof ItemStack item && item.getCount() < amount) {
            StoragousProgress.disk((NetworkNode) (Object) this, "item");
        } else if (action == Action.PERFORM && remainder instanceof FluidStack fluid && fluid.getAmount() < amount) {
            StoragousProgress.disk((NetworkNode) (Object) this, "fluid");
        }
        return remainder;
    }
}
