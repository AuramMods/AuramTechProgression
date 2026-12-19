package art.arcane.auramtechprogression.mixin.draconicevolution;

import art.arcane.auramtechprogression.compat.draconicevolution.DraconicAdaptations;
import art.arcane.auramtechprogression.compat.draconicevolution.DraconicProgress;
import com.brandon3055.draconicevolution.items.tools.DislocatorAdvanced;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DislocatorAdvanced.class, remap = false)
abstract class DislocationWorkMixin {
    @ModifyExpressionValue(method = "handleBlink", at = @At(value = "FIELD",
            target = "Lcom/brandon3055/draconicevolution/DEConfig;dislocatorBlinksPerPearl:I"))
    private int auram$extendPearl(int nativeCount, ServerPlayer player, ItemStack stack, boolean showFuel) {
        return Math.min(Byte.MAX_VALUE, nativeCount + DraconicAdaptations.benefit(player, DraconicAdaptations.Perk.PEARL));
    }

    @Inject(method = "handleBlink", at = @At("HEAD"))
    private void auram$beginBlink(ServerPlayer player, ItemStack stack, boolean showFuel, CallbackInfo ci,
                                  @Share("origin") LocalRef<Vec3> origin) {
        origin.set(player.position());
    }

    @Inject(method = "handleBlink", at = @At("TAIL"))
    private void auram$endBlink(ServerPlayer player, ItemStack stack, boolean showFuel, CallbackInfo ci,
                                @Share("origin") LocalRef<Vec3> origin) {
        if (player.position().distanceToSqr(origin.get()) >= 1) {
            DraconicProgress.repeat(player, "transport/blink", 16, 1, 24);
        }
    }
}
