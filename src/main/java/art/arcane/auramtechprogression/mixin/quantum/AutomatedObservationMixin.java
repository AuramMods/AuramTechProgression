package art.arcane.auramtechprogression.mixin.quantum;

import art.arcane.auramtechprogression.compat.quantum.QuantumProgress;
import art.arcane.auramtechprogression.compat.quantum.QuantumControls;
import com.acikek.qcraft.block.qblock.QBlock;
import com.acikek.qcraft.world.QBlockTickListener;
import com.acikek.qcraft.world.state.QBlockData;
import com.acikek.qcraft.world.state.location.QBlockLocation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = QBlockTickListener.class, remap = false)
abstract class AutomatedObservationMixin {
    @WrapOperation(method = "observeWorld", at = @At(value = "INVOKE",
            target = "Lcom/acikek/qcraft/world/state/QBlockData;unobserve(Lcom/acikek/qcraft/world/state/location/QBlockLocation;Lnet/minecraft/server/level/ServerLevel;)V"), require = 2)
    private static void auram$hold(QBlockData data, QBlockLocation location, ServerLevel level, Operation<Void> original) {
        if (!QuantumControls.held(level, location)) original.call(data, location, level);
    }

    @WrapOperation(method = "observeWorld", at = @At(value = "INVOKE",
            target = "Lcom/acikek/qcraft/world/state/QBlockData;observe(Lcom/acikek/qcraft/world/state/location/QBlockLocation;Lnet/minecraft/server/level/ServerLevel;Lcom/acikek/qcraft/block/qblock/QBlock$Face;Lcom/acikek/qcraft/block/qblock/QBlock$Observation;Lnet/minecraft/world/entity/player/Player;)V"))
    private static void auram$recordOwnedObserver(QBlockData data, QBlockLocation location, ServerLevel level,
                                                  QBlock.Face face, QBlock.Observation mode, Player nearest,
                                                  Operation<Void> vanilla, @Local Direction machine) {
        vanilla.call(data, location, level, face, mode, nearest);
        if (location.displayedFace == face.index) QuantumProgress.automated(level, location, location.pos.relative(machine));
    }
}
