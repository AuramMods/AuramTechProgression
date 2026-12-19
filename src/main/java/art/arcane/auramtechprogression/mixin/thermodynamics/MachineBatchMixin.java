package art.arcane.auramtechprogression.mixin.thermodynamics;

import art.arcane.auramtechprogression.compat.thermal.ThermodynamicsAdaptations;
import art.arcane.auramtechprogression.compat.thermal.ThermodynamicsProgress;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashSet;
import java.util.Set;

@Pseudo
@Mixin(targets = "cofh.thermal.lib.common.block.entity.MachineBlockEntity", remap = false)
abstract class MachineBatchMixin {
    @Unique private Set<String> auram$integrationOutputs;

    @ModifyExpressionValue(method = "processStart", at = @At(value = "INVOKE",
            target = "Lcofh/thermal/lib/util/recipes/internal/IMachineRecipe;getEnergy(Lcofh/thermal/lib/util/recipes/IMachineInventory;)I"))
    private int auram$calibrateBatch(int energy) {
        var player = ThermodynamicsProgress.operator((BlockEntity) (Object) this);
        return ThermodynamicsProgress.reduce(energy,
                ThermodynamicsAdaptations.benefit(player, ThermodynamicsAdaptations.Perk.PROCESS));
    }

    @Inject(method = "processFinish", at = @At("HEAD"))
    private void auram$beginBatchReceipt(CallbackInfo ci) {
        auram$integrationOutputs = null;
    }

    @WrapOperation(method = "resolveOutputs", at = @At(value = "INVOKE",
            target = "Lcofh/lib/common/inventory/ItemStorageCoFH;setItemStack(Lnet/minecraft/world/item/ItemStack;)V"))
    private void auram$observeNewOutput(@Coerce Object slot, ItemStack stack, Operation<Void> original) {
        original.call(slot, stack);
        auram$recordOutput(stack);
    }

    @WrapOperation(method = "resolveOutputs", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;m_41769_(I)V"))
    private void auram$observeMoreOutput(ItemStack stack, int count, Operation<Void> original) {
        original.call(stack, count);
        if (count > 0) auram$recordOutput(stack);
    }

    @Unique
    private void auram$recordOutput(ItemStack stack) {
        if (!ThermodynamicsProgress.trackedIntegration(stack)) return;
        if (auram$integrationOutputs == null) auram$integrationOutputs = new HashSet<>();
        auram$integrationOutputs.add(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }

    @Inject(method = "processFinish", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lcofh/thermal/lib/common/block/entity/MachineBlockEntity;resolveInputs()V"))
    private void auram$paidBatch(CallbackInfo ci) {
        ThermodynamicsProgress.machine((BlockEntity) (Object) this,
                auram$integrationOutputs == null ? Set.of() : auram$integrationOutputs);
        auram$integrationOutputs = null;
    }
}
