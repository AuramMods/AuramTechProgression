package art.arcane.auramtechprogression.mixin.tomsstorage.progression;

import art.arcane.auramtechprogression.compat.accounting.AccountingProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.tom.storagemod.gui.CraftingTerminalMenu;
import com.tom.storagemod.platform.PlatformRecipe;
import com.tom.storagemod.tile.CraftingTerminalBlockEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = CraftingTerminalBlockEntity.class, remap = false)
abstract class CraftingDeskMixin {
    @Shadow private PlatformRecipe currentRecipe;

    @WrapMethod(method = "craft")
    private void auram$paidResult(Player player, Operation<Void> original) {
        boolean paidCraft = currentRecipe != null && player.containerMenu instanceof CraftingTerminalMenu menu
                && (Object) menu.getTerminal() == this;
        original.call(player);
        if (paidCraft) AccountingProgress.craftedAtDesk(player);
    }
}
