package art.arcane.auramtechprogression.mixin.pneumatics;

import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsWorkshop;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import me.desht.pneumaticcraft.common.drone.IDroneBase;
import me.desht.pneumaticcraft.common.drone.ai.DroneAIImExBase;
import me.desht.pneumaticcraft.common.drone.progwidgets.ProgWidgetInventoryBase;
import me.desht.pneumaticcraft.common.drone.ai.DroneEntityAIInventoryImport;
import net.minecraft.core.BlockPos;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = DroneEntityAIInventoryImport.class, remap = false)
abstract class DroneImportMixin extends DroneAIImExBase<ProgWidgetInventoryBase> {
    protected DroneImportMixin(IDroneBase drone, ProgWidgetInventoryBase program) {
        super(drone, program);
    }

    @WrapMethod(method = "tryImport")
    private boolean auram$imported(IItemHandler source, BlockPos pos, boolean simulate, Operation<Boolean> original) {
        if (simulate) return original.call(source, pos, true);
        int before = PneumaticsWorkshop.itemCount(drone.getInv());
        int sourceBefore = PneumaticsWorkshop.itemCount(source);
        boolean result = original.call(source, pos, false);
        int after = PneumaticsWorkshop.itemCount(drone.getInv());
        if (after > before && PneumaticsWorkshop.itemCount(source) < sourceBefore) {
            PneumaticsWorkshop.transferred(drone, "import", before, after);
        }
        return result;
    }
}
