package art.arcane.auramtechprogression.mixin.quantum;

import art.arcane.auramtechprogression.compat.quantum.Freight;
import art.arcane.auramtechprogression.compat.quantum.QuantumProgress;
import com.acikek.qcraft.advancement.QuantumTeleportationCriterion;
import com.acikek.qcraft.block.quantum_computer.QuantumComputer;
import com.acikek.qcraft.block.quantum_computer.QuantumComputerBlockEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(value = QuantumComputer.class, remap = false)
abstract class QuantumComputerWorkMixin {
    @Inject(method = "findConnection", at = @At("TAIL"), require = 1)
    private static void auram$platforms(ServerLevel level, BlockPos pos, CallbackInfoReturnable<?> callback,
                                       @Local(ordinal = 0) BoundingBox source, @Local(ordinal = 1) BoundingBox target) {
        Freight.platforms(source, target);
    }

    @Inject(method = "energize", at = @At("HEAD"), cancellable = true, require = 1)
    private static void auram$departure(ServerLevel level, QuantumComputerBlockEntity computer, ServerPlayer player,
                                        CallbackInfoReturnable<QuantumComputer.Status> callback) {
        if (!Freight.departure(player, computer)) callback.setReturnValue(QuantumComputer.Status.SWAP_FAILED);
    }

    @WrapOperation(method = "energize", at = @At(value = "INVOKE",
            target = "Lcom/acikek/qcraft/advancement/QuantumTeleportationCriterion;trigger(Lnet/minecraft/server/level/ServerPlayer;[I)V"))
    private static void auram$recordActualCargo(QuantumTeleportationCriterion trigger, ServerPlayer player, int[] size,
                                                 Operation<Void> vanilla, @Local List<?> changes,
                                                 @Local(argsOnly = true) QuantumComputerBlockEntity computer) {
        vanilla.call(trigger, player, size);
        if (!changes.isEmpty()) Freight.completed(player, computer, size);
    }
}
