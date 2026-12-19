package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.block.core.tile.FluidExtractorTile;
import com.hrznstudio.titanium.component.fluid.SidedFluidTankComponent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = FluidExtractorTile.class, remap = false)
abstract class ExtractLatexWorkMixin {
    @WrapOperation(method = "work", at = @At(value = "INVOKE",
            target = "Lcom/hrznstudio/titanium/component/fluid/SidedFluidTankComponent;fillForced(Lnet/minecraftforge/fluids/FluidStack;Lnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;)I"))
    private int auram$acceptedFluid(SidedFluidTankComponent<?> tank, FluidStack fluid, IFluidHandler.FluidAction action,
                                   Operation<Integer> original) {
        int accepted = original.call(tank, fluid, action);
        if (action.execute() && accepted > 0) {
            var tile = (FluidExtractorTile) (Object) this;
            IndustrialistProgress.work(tile, "work/latex", 12, 2, 34);
        }
        return accepted;
    }
}
