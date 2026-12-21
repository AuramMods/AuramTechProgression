package art.arcane.auramtechprogression.mixin.storagous;

import art.arcane.auramtechprogression.compat.storagous.RainCheck;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.refinedmods.refinedstorage.api.storage.IStorage;
import com.refinedmods.refinedstorage.api.util.Action;
import com.refinedmods.refinedstorage.apiimpl.network.Network;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;

import java.util.function.Predicate;

@Mixin(value = Network.class, remap = false)
abstract class ReservationMixin {
    @WrapMethod(method = "extractItem")
    private ItemStack auram$items(ItemStack sample, int size, int flags, Action action, Predicate<IStorage<ItemStack>> filter,
                                  Operation<ItemStack> original) {
        int allowed = RainCheck.limit((Network) (Object) this, sample, size, flags);
        return allowed <= 0 ? ItemStack.EMPTY : original.call(sample, allowed, flags, action, filter);
    }

    @WrapMethod(method = "extractFluid")
    private FluidStack auram$fluids(FluidStack sample, int size, int flags, Action action, Predicate<IStorage<FluidStack>> filter,
                                    Operation<FluidStack> original) {
        int allowed = RainCheck.limit((Network) (Object) this, sample, size, flags);
        return allowed <= 0 ? FluidStack.EMPTY : original.call(sample, allowed, flags, action, filter);
    }
}
