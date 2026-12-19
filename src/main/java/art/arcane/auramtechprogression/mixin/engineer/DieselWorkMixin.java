package art.arcane.auramtechprogression.mixin.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerAdaptations;
import art.arcane.auramtechprogression.compat.engineer.EngineerProgress;
import blusunrize.immersiveengineering.api.multiblocks.blocks.env.IMultiblockContext;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.DieselGeneratorLogic;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = DieselGeneratorLogic.class, remap = false)
abstract class DieselWorkMixin {
    @ModifyVariable(method = "tickServer", at = @At("STORE"), index = 8)
    private int auram$reducePaidFuel(int cost, IMultiblockContext<?> context) {
        if (cost <= 0) return cost;
        var owner = EngineerProgress.owner(EngineerProgress.master(context.getLevel()));
        int bonus = EngineerAdaptations.benefit(owner, EngineerAdaptations.Perk.DIESEL);
        return bonus == 0 ? cost : Math.max(1, cost - (int) ((long) cost * bonus / 100));
    }

    @WrapOperation(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/fluids/capability/templates/FluidTank;drain(ILnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;)Lnet/minecraftforge/fluids/FluidStack;"))
    private FluidStack auram$recordFuelUse(FluidTank tank, int request, FluidAction action, Operation<FluidStack> vanilla,
                                          @Local(argsOnly = true) IMultiblockContext<?> context) {
        var drained = vanilla.call(tank, request, action);
        if (!drained.isEmpty()) {
            var owner = EngineerProgress.owner(EngineerProgress.master(context.getLevel()));
            EngineerProgress.work(owner, "work/diesel_generator", 16, "diesel", 1, 16);
        }
        return drained;
    }
}
