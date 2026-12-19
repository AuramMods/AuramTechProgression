package art.arcane.auramtechprogression.mixin.enderio.progression;

import art.arcane.auramtechprogression.compat.enderio.EnderProgress;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Pseudo
@Mixin(targets = "com.enderio.enderio.content.travel.TravelHandler", remap = false)
abstract class TravelHandlerMixin {
    @Inject(method = "teleportEvent", at = @At("RETURN"))
    private static void auram$acceptedTravel(Player player, Vec3 target, CallbackInfoReturnable<Optional<Vec3>> cir) {
        if (cir.getReturnValue().filter(point -> point.distanceToSqr(player.position()) > 0.01).isPresent()) {
            EnderProgress.travelled(player);
        }
    }
}
