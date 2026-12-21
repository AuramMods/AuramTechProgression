package art.arcane.auramtechprogression.mixin.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerProgress;
import blusunrize.immersiveengineering.api.multiblocks.blocks.env.IMultiblockContext;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.CokeOvenLogic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CokeOvenLogic.class, remap = false)
abstract class CokeOvenWorkMixin {
    @Inject(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/fluids/capability/templates/FluidTank;fill(Lnet/minecraftforge/fluids/FluidStack;Lnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;)I",
            shift = At.Shift.AFTER))
    private void auram$recordBatch(IMultiblockContext<CokeOvenLogic.State> context, CallbackInfo ci) {
        var owner = EngineerProgress.owner(EngineerProgress.master(context.getLevel()));
        EngineerProgress.coked(owner, context.getState().getInventory().getStackInSlot(1));
    }
}
