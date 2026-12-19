package art.arcane.auramtechprogression.mixin.psionic;

import art.arcane.auramtechprogression.compat.psionic.PsionicSpells;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vazkii.psi.api.spell.CompiledSpell;
import vazkii.psi.api.spell.SpellContext;
import vazkii.psi.api.spell.SpellPiece;

@Mixin(value = CompiledSpell.Action.class, remap = false)
abstract class SpellActionMixin {
    @WrapOperation(method = "execute", at = @At(value = "INVOKE",
            target = "Lvazkii/psi/api/spell/SpellPiece;execute(Lvazkii/psi/api/spell/SpellContext;)Ljava/lang/Object;"), require = 1)
    private Object auram$resolvedPiece(SpellPiece piece, SpellContext context, Operation<Object> original) {
        Object result = original.call(piece, context);
        PsionicSpells.pieceCompleted(context, piece, result);
        return result;
    }
}
