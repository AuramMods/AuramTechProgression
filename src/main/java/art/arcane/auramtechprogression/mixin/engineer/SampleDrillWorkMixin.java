package art.arcane.auramtechprogression.mixin.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerProgress;
import blusunrize.immersiveengineering.common.blocks.metal.SampleDrillBlockEntity;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.player.Player;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SampleDrillBlockEntity.class, remap = false)
abstract class SampleDrillWorkMixin {
    @Inject(method = "interact", at = @At(value = "FIELD",
            target = "Lblusunrize/immersiveengineering/common/blocks/metal/SampleDrillBlockEntity;process:I",
            opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
    private void auram$startSurvey(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) Player player) {
        EngineerProgress.establishOwner((SampleDrillBlockEntity) (Object) this, player);
    }

    @Inject(method = "interact", at = @At(value = "FIELD",
            target = "Lblusunrize/immersiveengineering/common/blocks/metal/SampleDrillBlockEntity;sample:Lnet/minecraft/world/item/ItemStack;",
            opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
    private void auram$recordRetrievedSample(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) Player player) {
        EngineerProgress.work(player, "survey/sample", 15, "survey", 3, 18);
    }
}
