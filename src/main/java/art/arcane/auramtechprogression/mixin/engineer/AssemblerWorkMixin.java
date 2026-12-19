package art.arcane.auramtechprogression.mixin.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerProgress;
import blusunrize.immersiveengineering.api.multiblocks.blocks.env.IMultiblockContext;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.AssemblerLogic;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(value = AssemblerLogic.class, remap = false)
abstract class AssemblerWorkMixin {
    @Inject(method = "tickServer", at = @At("TAIL"))
    private void auram$recordAssembledRecipe(IMultiblockContext<AssemblerLogic.State> context, CallbackInfo ci,
                                             @Local List<?> outputs) {
        if (outputs.isEmpty()) return;
        var owner = EngineerProgress.owner(EngineerProgress.master(context.getLevel()));
        EngineerProgress.work(owner, "work/assembler", 13, "production", 1, 24);
    }
}
