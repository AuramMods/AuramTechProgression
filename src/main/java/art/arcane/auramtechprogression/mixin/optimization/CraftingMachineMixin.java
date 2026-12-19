package art.arcane.auramtechprogression.mixin.optimization;

import art.arcane.auramtechprogression.compat.satiscraftory.OptimizationAdaptations;
import art.arcane.auramtechprogression.compat.satiscraftory.OptimizationProgress;
import art.arcane.satiscraftory.block.entity.CraftingMachineBlockEntity;
import art.arcane.satiscraftory.block.entity.CraftingMachineSpec;
import art.arcane.satiscraftory.recipe.CraftingMachineRecipes;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayDeque;

@Mixin(CraftingMachineBlockEntity.class)
abstract class CraftingMachineMixin {
    @ModifyReturnValue(method = "inputLimit", at = @At("RETURN"), remap = false)
    private int auram$staging(int base) {
        var machine = (CraftingMachineBlockEntity) (Object) this;
        if (base <= 0 || machine.spec().inputSlots() < 2) return base;
        int limit = OptimizationAdaptations.benefit(OptimizationProgress.owner(machine), OptimizationAdaptations.Perk.STAGING);
        return limit > 0 ? (int) Math.min(Integer.MAX_VALUE, base / 2L * limit) : base;
    }

    @WrapOperation(method = "process", remap = false, at = @At(value = "INVOKE", remap = false, target =
            "Lart/arcane/satiscraftory/block/entity/CraftingMachineSpec;energyCost(Lnet/minecraft/world/item/ItemStack;)I"))
    private int auram$powerCost(CraftingMachineSpec spec, ItemStack result, Operation<Integer> original) {
        var machine = (CraftingMachineBlockEntity) (Object) this;
        return OptimizationProgress.powerCost(machine, original.call(spec, result), OptimizationAdaptations.Perk.EFFICIENT);
    }

    @WrapOperation(method = "process", remap = false, at = @At(value = "INVOKE", remap = false, target =
            "Ljava/util/ArrayDeque;add(Ljava/lang/Object;)Z"))
    private boolean auram$paidOutput(ArrayDeque<ItemStack> ready, Object value, Operation<Boolean> original,
                                      @Local CraftingMachineRecipes.Plan plan) {
        boolean added = original.call(ready, value);
        if (added && value instanceof ItemStack result) {
            var machine = (CraftingMachineBlockEntity) (Object) this;
            OptimizationProgress.produced(machine, result);
            if (result.is(Items.CAKE) && "manufacturer".equals(OptimizationProgress.type(machine))
                    && plan.remainders().stream().filter(s -> s.is(Items.BUCKET)).mapToInt(ItemStack::getCount).sum() >= 3)
                OptimizationProgress.work(OptimizationProgress.owner(machine), "machine/bucket_remainder", 12, "production_remainder", 0, 0);
        }
        return added;
    }
}
