package art.arcane.auramtechprogression.mixin.nuclear;

import art.arcane.auramtechprogression.compat.nuclear.NuclearProgress;
import nc.radiation.RadiationDisplay;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RadiationDisplay.class, remap = false)
abstract class GeigerReportMixin {
    @Inject(method = "report", at = @At("RETURN"))
    private static void auram$survey(ServerPlayer reader, double dose, double maximum, double rate, CallbackInfo info) {
        NuclearProgress.work(reader, "field/survey", 10, "survey", 1, 8);
    }
}
