package art.arcane.auramtechprogression.mixin.optimization;

import art.arcane.auramtechprogression.compat.satiscraftory.OptimizationProgress;
import art.arcane.auramtechprogression.compat.satiscraftory.Traffic;
import art.arcane.satiscraftory.block.SplitterBlock;
import art.arcane.satiscraftory.block.entity.SmartSplitterBlockEntity;
import art.arcane.satiscraftory.block.entity.SplitterBlockEntity;
import art.arcane.satiscraftory.data.filter.SplitterFilterMode;
import art.arcane.satiscraftory.data.filter.SplitterOutput;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SplitterBlockEntity.class)
abstract class SplitterMixin {
    @WrapOperation(method = "tickServer", remap = false, at = @At(value = "INVOKE", remap = false, target =
            "Lart/arcane/satiscraftory/block/entity/SplitterBlockEntity;matchesOutput(Lnet/minecraft/core/Direction;Lnet/minecraft/world/item/ItemStack;Z)Z"))
    private boolean auram$lane(SplitterBlockEntity splitter, Direction side, ItemStack stack, boolean overflow, Operation<Boolean> original) {
        return original.call(splitter, side, stack, overflow) && Traffic.allow(splitter, side, overflow);
    }

    @WrapOperation(method = "tickServer", remap = false, at = @At(value = "INVOKE", ordinal = 1, remap = false, target =
            "Lart/arcane/satiscraftory/block/entity/ItemTransfers;insert(Lnet/minecraftforge/items/IItemHandler;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack auram$accepted(IItemHandler inventory, ItemStack single, boolean simulate, Operation<ItemStack> original,
                                     @Local(ordinal = 1) Direction output) {
        var remainder = original.call(inventory, single, simulate);
        if (!simulate && remainder.isEmpty() && !single.isEmpty()) {
            var router = (SplitterBlockEntity) (Object) this;
            var owner = OptimizationProgress.owner(router);
            if (router instanceof SmartSplitterBlockEntity smart) {
                Traffic.accepted(smart);
                OptimizationProgress.work(owner, "route/smart", 11, "routing", 1, 16);
                var input = smart.getBlockState().getValue(SplitterBlock.INPUT_FACING);
                var lane = SplitterOutput.fromDirection(input, output);
                if (lane != null) {
                    var mode = smart.mode(lane);
                    if (mode == SplitterFilterMode.OVERFLOW)
                        OptimizationProgress.work(owner, "route/overflow", 10, "routing_modes", 0, 0);
                    else if (mode == SplitterFilterMode.WHITELIST || mode == SplitterFilterMode.BLACKLIST)
                        OptimizationProgress.work(owner, "route/filtered", 10, "routing_modes", 0, 0);
                }
            } else OptimizationProgress.work(owner, "route/splitter", 10, "routing", 1, 16);
        }
        return remainder;
    }
}
