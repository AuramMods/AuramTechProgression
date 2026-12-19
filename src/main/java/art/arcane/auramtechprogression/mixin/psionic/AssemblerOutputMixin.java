package art.arcane.auramtechprogression.mixin.psionic;

import art.arcane.auramtechprogression.compat.psionic.PsionicProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vazkii.psi.common.block.tile.TileCADAssembler;
import vazkii.psi.common.block.tile.container.slot.SlotCADOutput;

@Mixin(value = SlotCADOutput.class, remap = false)
abstract class AssemblerOutputMixin {
    @WrapOperation(method = {"onTake", "m_142406_"}, at = @At(value = "INVOKE",
            target = "Lvazkii/psi/common/block/tile/TileCADAssembler;onCraftCAD(Lnet/minecraft/world/item/ItemStack;)V"), require = 1)
    private void auram$paidCadTake(TileCADAssembler assembler, ItemStack cad, Operation<Void> original,
                                   Player player, ItemStack taken) {
        original.call(assembler, cad);
        PsionicProgress.assembled(player, cad);
    }
}
