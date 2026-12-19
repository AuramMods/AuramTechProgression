package art.arcane.auramtechprogression.mixin.quantum;

import art.arcane.auramtechprogression.compat.quantum.QuantumProgress;
import com.acikek.qcraft.block.qblock.QBlock;
import com.acikek.qcraft.world.state.QBlockData;
import com.acikek.qcraft.world.state.location.QBlockLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = QBlockData.class, remap = false)
abstract class QBlockObservationMixin {
    @Inject(method = "observe(Lcom/acikek/qcraft/world/state/location/QBlockLocation;Lnet/minecraft/server/level/ServerLevel;Lcom/acikek/qcraft/block/qblock/QBlock$Face;Lcom/acikek/qcraft/block/qblock/QBlock$Observation;Lnet/minecraft/world/entity/player/Player;)V",
            at = @At("RETURN"))
    private void auram$recordObservation(QBlockLocation location, ServerLevel level, QBlock.Face face, QBlock.Observation observation,
                                         Player player, CallbackInfo ci) {
        if (observation == QBlock.Observation.PLAYER && location.displayedFace == face.index) {
            var data = (QBlockData) (Object) this;
            QuantumProgress.observe(level, location, data.frequencies.counterpart(location) != null, player);
        }
    }
}
