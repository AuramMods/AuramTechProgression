package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.block.agriculturehusbandry.tile.SlaughterFactoryTile;
import com.hrznstudio.titanium.component.fluid.SidedFluidTankComponent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SlaughterFactoryTile.class, remap = false)
abstract class SlaughterWorkMixin {
    @WrapOperation(method = "work", at = @At(value = "INVOKE",
            target = "Lcom/hrznstudio/titanium/component/fluid/SidedFluidTankComponent;fillForced(Lnet/minecraftforge/fluids/FluidStack;Lnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;)I"))
    private int auram$acceptedFluid(SidedFluidTankComponent<?> tank, FluidStack fluid, IFluidHandler.FluidAction action,
                                   Operation<Integer> original, @Share("slaughter") LocalBooleanRef recorded) {
        int accepted = original.call(tank, fluid, action);
        if (action.execute() && accepted > 0) {
            var tile = (SlaughterFactoryTile) (Object) this;
            if (!recorded.get()) {
                IndustrialistProgress.work(tile, "farm/slaughter", 18, 2, 34);
                recorded.set(true);
            }
            if (fluid.getFluid().isSame(com.buuz135.industrial.module.ModuleCore.PINK_SLIME.getSourceFluid().get())) {
                IndustrialistProgress.work(tile, "farm/pink", 18, 0, 0);
            }
        }
        return accepted;
    }
}
