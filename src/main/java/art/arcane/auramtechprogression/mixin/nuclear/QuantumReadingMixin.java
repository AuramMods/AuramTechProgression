package art.arcane.auramtechprogression.mixin.nuclear;

import art.arcane.auramtechprogression.compat.nuclear.NuclearProgress;
import nc.multiblock.quantum.QuantumPartEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = QuantumPartEntity.class, remap = false)
abstract class QuantumReadingMixin {
    @Shadow private int result;

    @Inject(method = "inspect", at = @At("RETURN"))
    private void auram$recordBit(ServerLevel level, ServerPlayer player, CallbackInfoReturnable<Component> callback) {
        if (result != 0) NuclearProgress.work(player, "quantum/measure", 18, "quantum", 0, 0);
    }
}
