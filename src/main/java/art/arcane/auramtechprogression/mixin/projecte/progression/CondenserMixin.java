package art.arcane.auramtechprogression.mixin.projecte.progression;

import art.arcane.auramtechprogression.compat.projecte.EquivalenceAdaptations;
import art.arcane.auramtechprogression.compat.projecte.EquivalenceProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import moze_intel.projecte.gameObjs.block_entities.CondenserBlockEntity;
import moze_intel.projecte.gameObjs.block_entities.CondenserMK2BlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CondenserBlockEntity.class)
abstract class CondenserMixin {
    @Shadow(remap = false) protected abstract boolean hasSpace();
    @Unique private int auram$successfulPushes;
    @Unique private int auram$cycleCredit;
    @Unique private long auram$lastExtra = Long.MIN_VALUE;
    @Unique private long auram$lastReward = Long.MIN_VALUE;

    @WrapOperation(method = "tickServer", remap = false, at = @At(value = "INVOKE", remap = false, target =
            "Lmoze_intel/projecte/gameObjs/block_entities/CondenserBlockEntity;condense()V"))
    private static void auram$step(CondenserBlockEntity machine, Operation<Void> original) {
        var state = (CondenserMixin) (Object) machine;
        int before = state.auram$successfulPushes;
        original.call(machine);
        if (machine instanceof CondenserMK2BlockEntity || machine.getLevel() == null
                || machine.requiredEmc <= 0 || before == state.auram$successfulPushes) return;
        int threshold = EquivalenceAdaptations.benefit(EquivalenceProgress.owner(machine), EquivalenceAdaptations.Perk.STEP);
        if (threshold == 0) {
            state.auram$cycleCredit = 0;
            return;
        }
        if (state.auram$cycleCredit < threshold) state.auram$cycleCredit += 2;
        long tick = machine.getLevel().getGameTime();
        if (state.auram$cycleCredit >= threshold && state.auram$lastExtra != tick && state.hasSpace()) {
            state.auram$cycleCredit %= threshold;
            state.auram$lastExtra = tick;
            original.call(machine);
        }
    }

    @WrapOperation(method = "pushStack", remap = false, at = @At(value = "INVOKE", remap = false, target =
            "Lnet/minecraftforge/items/ItemHandlerHelper;insertItemStacked(Lnet/minecraftforge/items/IItemHandler;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack auram$accepted(IItemHandler output, ItemStack stack, boolean simulate, Operation<ItemStack> original) {
        int requested = stack.getCount();
        var remainder = original.call(output, stack, simulate);
        var machine = (CondenserBlockEntity) (Object) this;
        if (!simulate && machine.requiredEmc > 0 && remainder.getCount() < requested) {
            auram$successfulPushes++;
            var level = machine.getLevel();
            if (level != null && auram$lastReward != level.getGameTime()) {
                auram$lastReward = level.getGameTime();
                var owner = EquivalenceProgress.owner(machine);
                EquivalenceProgress.work(owner, "condenser/output", 12, "condense", 1, 16);
                String type = BuiltInRegistries.BLOCK.getKey(machine.getBlockState().getBlock()).getPath();
                EquivalenceProgress.work(owner, "condenser/" + type, 8, "condense_tier", 0, 0);
            }
        }
        return remainder;
    }
}
