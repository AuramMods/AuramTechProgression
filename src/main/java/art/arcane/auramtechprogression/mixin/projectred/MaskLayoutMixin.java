package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.MaskLayout;
import mrtjp.projectred.fabrication.editor.EditorDataUtils;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = EditorDataUtils.class, remap = false)
abstract class MaskLayoutMixin {
    @Inject(method = "createFabricationCopy", at = @At("RETURN"), require = 1)
    private static void auram$layout(CompoundTag source, CallbackInfoReturnable<CompoundTag> callback) {
        MaskLayout.copy(source, callback.getReturnValue());
    }
}
