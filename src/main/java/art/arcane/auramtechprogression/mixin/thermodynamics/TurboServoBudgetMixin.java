package art.arcane.auramtechprogression.mixin.thermodynamics;

import art.arcane.auramtechprogression.compat.thermal.ThermodynamicsAdaptations;
import art.arcane.auramtechprogression.compat.thermal.ThermodynamicsProgress;
import cofh.thermal.dynamics.attachment.IAttachment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets = "cofh.thermal.dynamics.attachment.FluidTurboServoAttachment", remap = false)
abstract class TurboServoBudgetMixin {
    @ModifyArg(method = "lambda$tick$0", index = 0, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraftforge/fluids/capability/IFluidHandler;drain(ILnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;)Lnet/minecraftforge/fluids/FluidStack;"))
    private int auram$tunedTurboBudget(int amount) {
        var attachment = (IAttachment) (Object) this;
        var player = ThermodynamicsProgress.operator(attachment.world().getBlockEntity(attachment.pos()));
        return ThermodynamicsProgress.increase(amount,
                ThermodynamicsAdaptations.benefit(player, ThermodynamicsAdaptations.Perk.PUMP));
    }
}
