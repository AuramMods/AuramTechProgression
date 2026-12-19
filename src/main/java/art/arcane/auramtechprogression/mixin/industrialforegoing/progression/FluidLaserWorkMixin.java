package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.block.resourceproduction.tile.FluidLaserBaseTile;
import com.hrznstudio.titanium.component.fluid.SidedFluidTankComponent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = FluidLaserBaseTile.class, remap = false)
abstract class FluidLaserWorkMixin {
    @WrapOperation(method = "lambda$onWork$10", at = @At(value = "INVOKE",
            target = "Lcom/hrznstudio/titanium/component/fluid/SidedFluidTankComponent;fillForced(Lnet/minecraftforge/fluids/FluidStack;Lnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;)I"))
    private int auram$acceptedFluid(SidedFluidTankComponent<?> tank, FluidStack fluid, IFluidHandler.FluidAction action,
                                   Operation<Integer> original) {
        int accepted = original.call(tank, fluid, action);
        if (action.execute() && accepted > 0) {
            var tile = (FluidLaserBaseTile) (Object) this;
            IndustrialistProgress.work(tile, "laser/fluid", 20, 2, 34);
            if (fluid.getFluid().isSame(com.buuz135.industrial.module.ModuleCore.ETHER.getSourceFluid().get())) {
                IndustrialistProgress.work(tile, "laser/ether", 24, 0, 0);
            }
        }
        return accepted;
    }
}
