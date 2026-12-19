package art.arcane.auramtechprogression.mixin.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerAdaptations;
import art.arcane.auramtechprogression.compat.engineer.EngineerProgress;
import blusunrize.immersiveengineering.api.multiblocks.blocks.env.IMultiblockContext;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.CokeOvenLogic;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CokeOvenLogic.class, remap = false)
abstract class CokeOvenWorkMixin {
    @Inject(method = "tickServer", at = @At(value = "FIELD",
            target = "Lblusunrize/immersiveengineering/common/blocks/multiblocks/logic/CokeOvenLogic$State;processMax:I",
            opcode = Opcodes.PUTFIELD, ordinal = 3, shift = At.Shift.AFTER))
    private void auram$shortenNewBatch(IMultiblockContext<CokeOvenLogic.State> context, CallbackInfo ci) {
        var master = EngineerProgress.master(context.getLevel());
        int bonus = EngineerAdaptations.benefit(EngineerProgress.owner(master), EngineerAdaptations.Perk.COKE);
        if (bonus == 0) return;
        var state = context.getState();
        int ticks = state.get(CokeOvenLogic.State.BURN_TIME);
        state.set(CokeOvenLogic.State.BURN_TIME, Math.max(1, ticks - (int) ((long) ticks * bonus / 100)));
        context.markMasterDirty();
    }

    @Inject(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/fluids/capability/templates/FluidTank;fill(Lnet/minecraftforge/fluids/FluidStack;Lnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;)I",
            shift = At.Shift.AFTER))
    private void auram$recordBatch(IMultiblockContext<CokeOvenLogic.State> context, CallbackInfo ci) {
        var owner = EngineerProgress.owner(EngineerProgress.master(context.getLevel()));
        EngineerProgress.work(owner, "work/coke_oven", 12, "coking", 1, 14);
    }
}
