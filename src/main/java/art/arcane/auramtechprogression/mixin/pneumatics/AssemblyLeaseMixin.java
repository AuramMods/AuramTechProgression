package art.arcane.auramtechprogression.mixin.pneumatics;

import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsWorkshop;
import me.desht.pneumaticcraft.common.block.entity.AssemblyControllerBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AssemblyControllerBlockEntity.class, remap = false)
abstract class AssemblyLeaseMixin {
    @Shadow private AssemblyControllerBlockEntity.AssemblySystem assemblySystem;

    @Inject(method = "tickServer", at = @At("RETURN"))
    private void auram$observeAssembly(CallbackInfo callback) {
        var control = (AssemblyControllerBlockEntity) (Object) this;
        if (assemblySystem != null && control.curProgram != null && !control.hasProblem) {
            PneumaticsWorkshop.attachExport(control, assemblySystem.getExportUnit());
        }
    }
}
