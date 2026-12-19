package art.arcane.auramtechprogression.mixin.pneumatics;

import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsWorkshop;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import me.desht.pneumaticcraft.common.drone.IDroneBase;
import me.desht.pneumaticcraft.common.drone.ai.DroneAIImExBase;
import me.desht.pneumaticcraft.common.drone.progwidgets.ProgWidgetInventoryBase;
import me.desht.pneumaticcraft.common.drone.ai.DroneEntityAIInventoryExport;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = DroneEntityAIInventoryExport.class, remap = false)
abstract class DroneExportMixin extends DroneAIImExBase<ProgWidgetInventoryBase> {
    protected DroneExportMixin(IDroneBase drone, ProgWidgetInventoryBase program) {
        super(drone, program);
    }

    @WrapMethod(method = "export")
    private boolean auram$exported(BlockPos pos, boolean simulate, Operation<Boolean> original) {
        if (simulate) return original.call(pos, true);
        int before = PneumaticsWorkshop.itemCount(drone.getInv());
        boolean result = original.call(pos, false);
        int after = PneumaticsWorkshop.itemCount(drone.getInv());
        if (after < before) PneumaticsWorkshop.transferred(drone, "export", before, after);
        return result;
    }
}
