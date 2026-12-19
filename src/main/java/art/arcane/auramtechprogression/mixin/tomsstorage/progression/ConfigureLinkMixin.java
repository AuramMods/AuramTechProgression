package art.arcane.auramtechprogression.mixin.tomsstorage.progression;

import art.arcane.auramtechprogression.compat.accounting.AccountingProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.tom.storagemod.gui.InventoryLinkMenu;
import com.tom.storagemod.tile.InventoryCableConnectorBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = InventoryLinkMenu.class, remap = false)
abstract class ConfigureLinkMixin {
    @Shadow private InventoryCableConnectorBlockEntity te;
    @Shadow private Inventory pinv;

    @WrapMethod(method = "receive")
    private void auram$selectedChannel(CompoundTag message, Operation<Void> original) {
        original.call(message);
        if (te != null && !te.isRemote() && te.getChannel() != null && message.hasUUID("id") && message.getBoolean("select")
                && te.getChannel().equals(message.getUUID("id")) && pinv.player instanceof ServerPlayer player
                && te.stillValid(player)) {
            AccountingProgress.setOperator(te, player);
        }
    }
}
