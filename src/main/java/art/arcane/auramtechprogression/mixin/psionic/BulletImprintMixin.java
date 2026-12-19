package art.arcane.auramtechprogression.mixin.psionic;

import art.arcane.auramtechprogression.compat.psionic.PsionicSpells;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vazkii.psi.api.spell.Spell;

@Mixin(targets = "vazkii.psi.common.item.ItemSpellBullet\u0024SpellAcceptor", remap = false)
abstract class BulletImprintMixin {
    @Inject(method = "setSpell", at = @At("RETURN"), require = 1)
    private void auram$bulletImprinted(Player player, Spell spell, CallbackInfo callback) {
        if (spell != null) PsionicSpells.itemProgrammed(player, false);
    }
}
