package art.arcane.auramtechprogression.mixin.projecte.progression;

import art.arcane.auramtechprogression.compat.projecte.EquivalenceAdaptations;
import art.arcane.auramtechprogression.compat.projecte.EquivalenceProgress;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import moze_intel.projecte.gameObjs.block_entities.DMFurnaceBlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DMFurnaceBlockEntity.class)
abstract class FurnaceMixin {
    @ModifyReturnValue(method = "getItemBurnTime", at = @At("RETURN"), remap = false)
    private int auram$solidFuelDuration(int duration) {
        if (duration <= 0) return duration;
        var machine = (DMFurnaceBlockEntity) (Object) this;
        int rate = EquivalenceAdaptations.benefit(EquivalenceProgress.owner(machine), EquivalenceAdaptations.Perk.HEAT);
        return (int) Math.min(Integer.MAX_VALUE, duration + (long) duration * rate / 100L);
    }

    @WrapOperation(method = "smeltItem", remap = false, at = @At(value = "INVOKE", remap = false, target =
            "Lnet/minecraftforge/items/ItemHandlerHelper;insertItemStacked(Lnet/minecraftforge/items/IItemHandler;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack auram$output(IItemHandler output, ItemStack result, boolean simulate, Operation<ItemStack> original,
                                  @Share("accepted") LocalBooleanRef accepted) {
        int count = result.getCount();
        var remainder = original.call(output, result, simulate);
        accepted.set(!simulate && count > remainder.getCount());
        return remainder;
    }

    @Inject(method = "smeltItem", remap = false, at = @At("RETURN"))
    private void auram$paidSmelt(CallbackInfo ci, @Share("accepted") LocalBooleanRef accepted) {
        if (!accepted.get()) return;
        var machine = (DMFurnaceBlockEntity) (Object) this;
        var owner = EquivalenceProgress.owner(machine);
        EquivalenceProgress.work(owner, "furnace/smelt", 11, "smelt", 1, 16);
        String type = BuiltInRegistries.BLOCK.getKey(machine.getBlockState().getBlock()).getPath();
        EquivalenceProgress.work(owner, "furnace/" + type, 8, "smelt_tier", 0, 0);
    }
}
