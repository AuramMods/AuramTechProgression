package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.ElectricianWorkshop;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import mrtjp.projectred.fabrication.tile.LithographyTableBlockEntity;
import mrtjp.projectred.fabrication.tile.PackagingTableBlockEntity;
import mrtjp.projectred.fabrication.tile.PlottingTableBlockEntity;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = {PlottingTableBlockEntity.class, LithographyTableBlockEntity.class, PackagingTableBlockEntity.class}, remap = false)
abstract class FabricationReceiptMixin {
    @Shadow(remap = false) public abstract Container getInventory();

    @WrapMethod(method = "finishWork")
    private void auram$finish(Operation<Void> original) {
        ElectricianWorkshop.fabricate((BlockEntity) (Object) this, getInventory(), original::call);
    }
}
