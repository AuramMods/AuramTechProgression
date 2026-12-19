package art.arcane.auramtechprogression.mixin.pneumatics;

import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsWorkshop;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import me.desht.pneumaticcraft.common.block.entity.AssemblyIOUnitBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = AssemblyIOUnitBlockEntity.class, remap = false)
abstract class AssemblyExportMixin {
    @Shadow private byte state;
    @Shadow public abstract boolean isImportUnit();

    @WrapMethod(method = "putItemToCurrentDirection")
    private boolean auram$exported(Operation<Boolean> original) {
        var arm = (AssemblyIOUnitBlockEntity) (Object) this;
        // State 10 is the programmed drop-off. The later reset cycle can return unprocessed items.
        var result = state == 10 && !isImportUnit() ? arm.getPrimaryInventory().getStackInSlot(0) : null;
        boolean committed = original.call();
        if (committed && result != null && arm.getPrimaryInventory().getStackInSlot(0).isEmpty()) {
            PneumaticsWorkshop.assembled(arm, result);
        }
        return committed;
    }
}
