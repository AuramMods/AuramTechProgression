package art.arcane.auramtechprogression.mixin.optimization;

import art.arcane.auramtechprogression.compat.satiscraftory.OptimizationAdaptations;
import art.arcane.auramtechprogression.compat.satiscraftory.OptimizationProgress;
import art.arcane.satiscraftory.block.entity.SmelterBlockEntity;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SmelterBlockEntity.class)
abstract class SmelterMixin {
    @ModifyConstant(method = "insert", constant = @Constant(intValue = 1000), remap = false)
    private int auram$thermalTuning(int otherwise) {
        return OptimizationProgress.powerCost((SmelterBlockEntity) (Object) this, otherwise, OptimizationAdaptations.Perk.THERMAL);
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
