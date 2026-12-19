package art.arcane.auramtechprogression.mixin.psionic;

import art.arcane.auramtechprogression.compat.psionic.PsionicSpells;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vazkii.psi.api.spell.Spell;
import vazkii.psi.common.item.ItemSpellDrive;

@Mixin(value = ItemSpellDrive.class, remap = false)
abstract class DriveCopyMixin {
    @WrapOperation(method = {"useOn", "m_6225_"}, at = @At(value = "INVOKE",
            target = "Lvazkii/psi/common/item/ItemSpellDrive;setSpell(Lnet/minecraft/world/item/ItemStack;Lvazkii/psi/api/spell/Spell;)V"), require = 1)
    private void auram$copyToDrive(ItemStack drive, Spell spell, Operation<Void> original, UseOnContext use) {
        original.call(drive, spell);
        if (spell != null && ItemSpellDrive.getSpell(drive) != null) PsionicSpells.itemProgrammed(use.getPlayer(), true);
    }
}
