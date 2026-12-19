package art.arcane.auramtechprogression.mixin.tomsstorage.progression;

import art.arcane.auramtechprogression.compat.accounting.AccountingAdaptations;
import art.arcane.auramtechprogression.compat.accounting.AccountingProgress;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import com.tom.storagemod.item.AdvWirelessTerminalItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = AdvWirelessTerminalItem.class, remap = false)
abstract class AdvancedWirelessDeskMixin {
    @ModifyExpressionValue(method = "getRange", at = @At(value = "FIELD",
            target = "Lcom/tom/storagemod/Config;advWirelessRange:I"))
    private int auram$keepOpenRange(int range, @Local(argsOnly = true) Player player) {
        return AccountingAdaptations.remoteRange(player, range, true);
    }

    @WrapMethod(method = "activateTerminal")
    private static InteractionResult auram$openedBoundDesk(Level level, ItemStack stack, Player player,
                                                           InteractionHand hand, Operation<InteractionResult> original) {
        var previous = player.containerMenu;
        InteractionResult result = original.call(level, stack, player, hand);
        int range = stack.getItem() instanceof AdvWirelessTerminalItem terminal ? terminal.getRange(player, stack) : 0;
        AccountingProgress.remoteOpened(player, previous, true, range);
        return result;
    }
}
