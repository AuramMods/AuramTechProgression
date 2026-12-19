package art.arcane.auramtechprogression.mixin.psionic;

import art.arcane.auramtechprogression.compat.psionic.PsionicSpells;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vazkii.psi.api.spell.SpellContext;
import vazkii.psi.common.spell.trick.potion.PieceTrickPotionBase;

@Mixin(value = PieceTrickPotionBase.class, remap = false)
abstract class EffectWorkMixin {
    @WrapOperation(method = "execute", at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;addEffect(Lnet/minecraft/world/effect/MobEffectInstance;)Z"),
            @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;m_7292_(Lnet/minecraft/world/effect/MobEffectInstance;)Z")
    }, require = 1)
    private boolean auram$appliedEffect(LivingEntity entity, MobEffectInstance effect, Operation<Boolean> original,
                                       SpellContext context) {
        boolean applied = original.call(entity, effect);
        if (applied) PsionicSpells.completed(context, "exercise/status", 14, true);
        return applied;
    }
}
