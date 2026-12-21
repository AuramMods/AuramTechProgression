package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.block.generator.tile.BioReactorTile;
import com.hrznstudio.titanium.component.fluid.SidedFluidTankComponent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BioReactorTile.class, remap = false)
abstract class BioReactorWorkMixin {
    @Shadow private int getEfficiency() {
        throw new AssertionError();
    }

    @WrapOperation(method = "work", at = @At(value = "INVOKE",
            target = "Lcom/hrznstudio/titanium/component/fluid/SidedFluidTankComponent;fillForced(Lnet/minecraftforge/fluids/FluidStack;Lnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;)I"))
    private int auram$biofuelOutput(SidedFluidTankComponent<?> tank, FluidStack result, IFluidHandler.FluidAction action,
                                    Operation<Integer> original) {
        var reactor = (BioReactorTile) (Object) this;
        boolean diverse = getEfficiency() >= 3;
        int accepted = original.call(tank, result, action);
        if (accepted > 0) {
            IndustrialistProgress.work(reactor, "power/biofuel", 15, 2, 32);
            if (diverse) IndustrialistProgress.work(reactor, "power/diverse", 18, 0, 0);
        }
        return accepted;
    }
}
