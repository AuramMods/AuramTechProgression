package art.arcane.auramtechprogression.mixin.psionic;

import art.arcane.auramtechprogression.compat.psionic.Orbit;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vazkii.psi.api.spell.SpellContext;
import vazkii.psi.common.core.handler.PlayerDataHandler.PlayerData;

@Mixin(value = PlayerData.class, remap = false)
abstract class OrbitMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lvazkii/psi/api/spell/SpellContext;isValid()Z"), require = 1)
    private boolean auram$anchor(SpellContext context, Operation<Boolean> original) {
        if (!original.call(context)) return false;
        if (Orbit.anchor(context)) return true;
        ((PlayerData) (Object) this).stopLoopcast();
        return false;
    }
}
