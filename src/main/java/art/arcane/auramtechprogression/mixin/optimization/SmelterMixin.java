package art.arcane.auramtechprogression.mixin.optimization;

import art.arcane.auramtechprogression.compat.satiscraftory.OptimizationProgress;
import art.arcane.auramtechprogression.compat.satiscraftory.Traffic;
import art.arcane.satiscraftory.block.entity.SmelterBlockEntity;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SmelterBlockEntity.class)
abstract class SmelterMixin {
    @Inject(method = "insert", remap = false, at = @At("RETURN"))
    private void auram$stall(ItemStack input, boolean simulate, CallbackInfoReturnable<ItemStack> result) {
        if (!simulate && !input.isEmpty() && result.getReturnValue().getCount() == input.getCount())
            Traffic.refused((SmelterBlockEntity) (Object) this, input);
    }

    @Inject(method = "insert", remap = false, at = @At(value = "INVOKE", shift = At.Shift.AFTER, remap = false, target =
            "Lart/arcane/satiscraftory/block/entity/SmelterBlockEntity;flushOutput()Z"))
    private void auram$paidSmelt(ItemStack input, boolean simulate, CallbackInfoReturnable<ItemStack> ci,
                                @Local(ordinal = 0) int cost) {
        var owner = OptimizationProgress.owner((SmelterBlockEntity) (Object) this);
        if (cost > 0) OptimizationProgress.work(owner, "machine/smelter", 11, "smelting", 1, 16);
        else OptimizationProgress.work(owner, "machine/pass_through", 6, "smelter_routing", 0, 0);
    }
}
