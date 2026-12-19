package art.arcane.auramtechprogression.mixin.storagous;

import art.arcane.auramtechprogression.compat.storagous.StoragousProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.refinedmods.refinedstorage.apiimpl.network.node.ExporterNetworkNode;
import com.refinedmods.refinedstorage.apiimpl.network.node.NetworkNode;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ExporterNetworkNode.class, remap = false)
abstract class ExporterMixin {
    @WrapOperation(method = "update", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/items/ItemHandlerHelper;insertItem(Lnet/minecraftforge/items/IItemHandler;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack auram$exportedItem(IItemHandler handler, ItemStack stack, boolean simulate, Operation<ItemStack> original) {
        int count = stack.getCount();
        var remainder = original.call(handler, stack, simulate);
        if (!simulate && remainder.getCount() < count) StoragousProgress.bus((NetworkNode) (Object) this, "export", "item");
        return remainder;
    }

    @WrapOperation(method = "update", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/fluids/capability/IFluidHandler;fill(Lnet/minecraftforge/fluids/FluidStack;Lnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;)I"))
    private int auram$exportedFluid(IFluidHandler handler, FluidStack stack, IFluidHandler.FluidAction mode, Operation<Integer> original) {
        int filled = original.call(handler, stack, mode);
        if (mode.execute() && filled > 0) StoragousProgress.bus((NetworkNode) (Object) this, "export", "fluid");
        return filled;
    }
}
