package art.arcane.auramtechprogression.mixin.thermodynamics;

import art.arcane.auramtechprogression.compat.thermal.ThermodynamicsAdaptations;
import art.arcane.auramtechprogression.compat.thermal.ThermodynamicsProgress;
import cofh.thermal.dynamics.attachment.IAttachment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Pseudo
@Mixin(targets = "cofh.thermal.dynamics.attachment.FluidServoAttachment", remap = false)
abstract class ServoBudgetMixin {
    @ModifyConstant(method = "lambda$tick$0", constant = @Constant(intValue = 50))
    private int auram$servoRefill(int amount) {
        return auram$tuned(amount);
    }

    @ModifyConstant(method = "lambda$tick$0", constant = @Constant(intValue = 1000))
    private int auram$servoBurst(int amount) {
        return auram$tuned(amount);
    }

    @Unique
    private int auram$tuned(int amount) {
        var attachment = (IAttachment) (Object) this;
        var player = ThermodynamicsProgress.operator(attachment.world().getBlockEntity(attachment.pos()));
        return ThermodynamicsProgress.increase(amount,
                ThermodynamicsAdaptations.benefit(player, ThermodynamicsAdaptations.Perk.PUMP));
    }
}
