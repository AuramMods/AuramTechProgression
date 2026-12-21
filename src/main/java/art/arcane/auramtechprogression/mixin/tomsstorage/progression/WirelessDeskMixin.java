package art.arcane.auramtechprogression.mixin.tomsstorage.progression;

import art.arcane.auramtechprogression.compat.accounting.AccountingProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.tom.storagemod.item.WirelessTerminalItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = WirelessTerminalItem.class, remap = false)
abstract class WirelessDeskMixin {
    @WrapMethod(method = "use", remap = true)
    private InteractionResultHolder<ItemStack> auram$openedDesk(Level level, Player player, InteractionHand hand,
                                                                Operation<InteractionResultHolder<ItemStack>> original) {
        var previous = player.containerMenu;
        var result = original.call(level, player, hand);
        AccountingProgress.remoteOpened(player, previous, false, 0);
        return result;
    }
}
