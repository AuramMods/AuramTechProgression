package art.arcane.auramtechprogression.mixin.quantum;

import art.arcane.auramtechprogression.compat.quantum.QuantumAdaptations;
import art.arcane.auramtechprogression.compat.quantum.QuantumProgress;
import com.acikek.qcraft.advancement.QuantumTeleportationCriterion;
import com.acikek.qcraft.block.quantum_computer.QuantumComputer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(value = QuantumComputer.class, remap = false)
abstract class QuantumComputerWorkMixin {
    @WrapOperation(method = "energize", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;setDamageValue(I)V", remap = true))
    private static void auram$preservePaidCharge(ItemStack cell, int damage, Operation<Void> vanilla,
                                                  @Local(argsOnly = true) ServerPlayer player, @Local List<?> changes) {
        if (changes.isEmpty() || !QuantumAdaptations.retainCharge(player)) vanilla.call(cell, damage);
    }

    @WrapOperation(method = "energize", at = @At(value = "INVOKE",
            target = "Lcom/acikek/qcraft/advancement/QuantumTeleportationCriterion;trigger(Lnet/minecraft/server/level/ServerPlayer;[I)V"))
    private static void auram$recordActualCargo(QuantumTeleportationCriterion trigger, ServerPlayer player, int[] size,
                                                 Operation<Void> vanilla, @Local List<?> changes) {
        vanilla.call(trigger, player, size);
        if (!changes.isEmpty()) QuantumProgress.swapped(player, size);
    }
}
