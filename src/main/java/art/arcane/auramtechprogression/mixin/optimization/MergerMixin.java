package art.arcane.auramtechprogression.mixin.optimization;

import art.arcane.auramtechprogression.compat.satiscraftory.OptimizationProgress;
import art.arcane.satiscraftory.block.entity.MergerBlockEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MergerBlockEntity.class)
abstract class MergerMixin {
    @WrapOperation(method = "tickServer", remap = false, at = @At(value = "INVOKE", ordinal = 1, remap = false, target =
            "Lart/arcane/satiscraftory/block/entity/ItemTransfers;insert(Lnet/minecraftforge/items/IItemHandler;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack auram$accepted(IItemHandler inventory, ItemStack single, boolean simulate, Operation<ItemStack> original) {
        var remainder = original.call(inventory, single, simulate);
        if (!simulate && remainder.isEmpty() && !single.isEmpty()) {
            var router = (MergerBlockEntity) (Object) this;
            OptimizationProgress.work(OptimizationProgress.owner(router), "route/merger", 10, "routing", 1, 16);
        }
        return remainder;
    }
}
