package art.arcane.auramtechprogression.mixin.psionic;

import art.arcane.auramtechprogression.compat.psionic.PsionicAdaptations;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vazkii.psi.common.item.tool.ItemPsimetalAxe;
import vazkii.psi.common.item.tool.ItemPsimetalPickaxe;
import vazkii.psi.common.item.tool.ItemPsimetalShovel;
import vazkii.psi.common.item.tool.ItemPsimetalSword;

@Mixin(value = {ItemPsimetalAxe.class, ItemPsimetalPickaxe.class, ItemPsimetalShovel.class, ItemPsimetalSword.class}, remap = false)
abstract class ToolRepairMixin {
    @WrapOperation(method = {"inventoryTick", "m_6883_"}, at = @At(value = "INVOKE",
            target = "Lvazkii/psi/common/item/tool/IPsimetalTool;regen(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/Entity;)V"), require = 1)
    private void auram$repairPsimetalTool(ItemStack tool, Entity owner, Operation<Void> original) {
        if (owner instanceof Player player && tool.getDamageValue() > 0) {
            PsionicAdaptations.repair(player, () -> original.call(tool, owner));
        } else {
            original.call(tool, owner);
        }
    }
}
