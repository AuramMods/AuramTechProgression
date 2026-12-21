package art.arcane.auramtechprogression.mixin.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerProgress;
import blusunrize.immersiveengineering.common.items.WireCoilItem;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.world.InteractionResult;

@Mixin(value = WireCoilItem.class, remap = false)
abstract class WireCoilMixin {
    @Inject(method = "doCoilUse", at = @At(value = "INVOKE",
            target = "Lblusunrize/immersiveengineering/common/util/Utils;unlockIEAdvancement(Lnet/minecraft/world/entity/player/Player;Ljava/lang/String;)V",
            shift = At.Shift.AFTER))
    private static void auram$recordConnection(CallbackInfoReturnable<InteractionResult> cir, @Local(argsOnly = true) Player player) {
        EngineerProgress.work(player, "wire/connection", 11, "wire", 2, 16);
    }
}
