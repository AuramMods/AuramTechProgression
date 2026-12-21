package art.arcane.auramtechprogression.mixin.nuclear;

import art.arcane.auramtechprogression.compat.nuclear.NuclearProgress;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import nc.radiation.GeigerBlock;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = GeigerBlock.class, remap = false)
abstract class GeigerBlockMixin {
    @ModifyExpressionValue(method = {"use", "m_6227_"}, at = @At(value = "INVOKE",
            target = "Lnc/radiation/WorldRadiation;rate(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)D"))
    private double auram$survey(double rate, @Local(argsOnly = true) Player reader) {
        if (reader instanceof ServerPlayer player) NuclearProgress.work(player, "field/survey", 10, "survey", 1, 8);
        return rate;
    }
}
