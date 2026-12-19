package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistAdaptations;
import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.block.core.tile.DissolutionChamberTile;
import com.hrznstudio.titanium.component.fluid.SidedFluidTankComponent;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = DissolutionChamberTile.class, remap = false)
abstract class DissolutionWorkMixin {
    @ModifyReturnValue(method = "getMaxProgress", at = @At("RETURN"))
    private int auram$batchDuration(int ticks) {
        return IndustrialistAdaptations.chamberTicks((DissolutionChamberTile) (Object) this, ticks);
    }

    @WrapOperation(method = "lambda$onFinish$7", at = @At(value = "INVOKE",
            target = "Lcom/hrznstudio/titanium/component/fluid/SidedFluidTankComponent;fillForced(Lnet/minecraftforge/fluids/FluidStack;Lnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;)I"))
    private int auram$fluidResult(SidedFluidTankComponent<?> tank, FluidStack fluid, IFluidHandler.FluidAction action,
                                  Operation<Integer> original, @Share("filled") LocalBooleanRef filled) {
        int accepted = original.call(tank, fluid, action);
        filled.set(accepted > 0);
        return accepted;
    }

    @WrapOperation(method = "lambda$onFinish$7", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/items/ItemHandlerHelper;insertItem(Lnet/minecraftforge/items/IItemHandler;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack auram$batchResult(IItemHandler output, ItemStack result, boolean simulate, Operation<ItemStack> original,
                                       @Share("filled") LocalBooleanRef filled) {
        int before = result.getCount();
        ItemStack remainder = original.call(output, result, simulate);
        if (filled.get() || remainder.getCount() < before) {
            IndustrialistProgress.dissolved((DissolutionChamberTile) (Object) this, result);
        }
        return remainder;
    }
}
