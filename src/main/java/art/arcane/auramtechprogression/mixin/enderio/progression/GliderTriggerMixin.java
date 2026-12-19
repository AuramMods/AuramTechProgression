package art.arcane.auramtechprogression.mixin.enderio.progression;

import art.arcane.auramtechprogression.compat.enderio.EnderProgress;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.enderio.enderio.content.tools.hang_glider.UseGliderTrigger", remap = false)
abstract class GliderTriggerMixin {
    @Inject(method = "trigger", at = @At("TAIL"))
    private void auram$deployed(ServerPlayer player, CallbackInfo ci) {
        EnderProgress.glided(player);
    }
}
