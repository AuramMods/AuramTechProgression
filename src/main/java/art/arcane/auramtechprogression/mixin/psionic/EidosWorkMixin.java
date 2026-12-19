package art.arcane.auramtechprogression.mixin.psionic;

import art.arcane.auramtechprogression.compat.psionic.PsionicSpells;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import vazkii.psi.api.spell.SpellContext;
import vazkii.psi.common.core.handler.PlayerDataHandler;
import vazkii.psi.common.spell.trick.PieceTrickEidosReversal;

@Mixin(value = PieceTrickEidosReversal.class, remap = false)
abstract class EidosWorkMixin {
    @WrapMethod(method = "execute")
    private Object auram$beginReversal(SpellContext context, Operation<Object> original) {
        var data = PlayerDataHandler.get(context.caster);
        boolean started = data.isReverting;
        Object result = original.call(context);
        if (!started && data.isReverting) PsionicSpells.completed(context, "exercise/eidos", 18, true);
        return result;
    }
}
