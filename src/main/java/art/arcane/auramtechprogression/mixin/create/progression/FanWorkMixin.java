package art.arcane.auramtechprogression.mixin.create.progression;

import art.arcane.auramtechprogression.compat.create.progression.CreationistProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.foundation.advancement.CreateAdvancement;
import com.simibubi.create.content.kinetics.fan.AirCurrent;
import com.simibubi.create.content.kinetics.fan.EncasedFanBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = AirCurrent.class, remap = false)
abstract class FanWorkMixin {
    @WrapOperation(method = {"tickAffectedEntities", "lambda$tickAffectedHandlers$2"}, at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/kinetics/fan/EncasedFanBlockEntity;award(Lcom/simibubi/create/foundation/advancement/CreateAdvancement;)V"))
    private void auram$fanProcessed(EncasedFanBlockEntity fan, CreateAdvancement advancement, Operation<Void> original) {
        original.call(fan, advancement);
        CreationistProgress.work(fan, "work/fan", 15, 2, 32);
    }
}
