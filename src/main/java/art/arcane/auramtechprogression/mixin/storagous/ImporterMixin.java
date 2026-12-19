package art.arcane.auramtechprogression.mixin.storagous;

import art.arcane.auramtechprogression.compat.storagous.StoragousProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.refinedmods.refinedstorage.api.network.INetwork;
import com.refinedmods.refinedstorage.apiimpl.network.node.ImporterNetworkNode;
import com.refinedmods.refinedstorage.apiimpl.network.node.NetworkNode;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ImporterNetworkNode.class, remap = false)
abstract class ImporterMixin {
    @WrapOperation(method = "update", at = @At(value = "INVOKE",
            target = "Lcom/refinedmods/refinedstorage/api/network/INetwork;insertItemTracked(Lnet/minecraft/world/item/ItemStack;I)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack auram$importedItem(INetwork network, ItemStack stack, int count, Operation<ItemStack> original) {
        var remainder = original.call(network, stack, count);
        if (remainder.getCount() < count) StoragousProgress.bus((NetworkNode) (Object) this, "import", "item");
        return remainder;
    }

    @WrapOperation(method = "update", at = @At(value = "INVOKE",
            target = "Lcom/refinedmods/refinedstorage/api/network/INetwork;insertFluidTracked(Lnet/minecraftforge/fluids/FluidStack;I)Lnet/minecraftforge/fluids/FluidStack;"))
    private FluidStack auram$importedFluid(INetwork network, FluidStack stack, int amount, Operation<FluidStack> original) {
        var remainder = original.call(network, stack, amount);
        if (remainder.getAmount() < amount) StoragousProgress.bus((NetworkNode) (Object) this, "import", "fluid");
        return remainder;
    }
}
