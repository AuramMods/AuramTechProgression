package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.block.transportstorage.transporter.TransporterFluidType;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = TransporterFluidType.class, remap = false)
abstract class FluidTransportWorkMixin {
    @WrapOperation(method = "lambda$update$1", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraftforge/fluids/capability/IFluidHandler;fill(Lnet/minecraftforge/fluids/FluidStack;Lnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;)I"))
    private int auram$deliveredFluid(IFluidHandler destination, FluidStack fluid, IFluidHandler.FluidAction action,
                                    Operation<Integer> original) {
        int accepted = original.call(destination, fluid, action);
        if (action.execute() && accepted > 0 && ((TransporterFluidType) (Object) this).getContainer() instanceof BlockEntity tile) {
            IndustrialistProgress.work(tile, "transport/fluid", 16, 2, 30);
        }
        return accepted;
    }
}
