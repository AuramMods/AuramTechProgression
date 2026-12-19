package art.arcane.auramtechprogression.mixin.tomsstorage.progression;

import art.arcane.auramtechprogression.compat.accounting.AccountingProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.tom.storagemod.gui.InventoryConnectorFilterMenu;
import com.tom.storagemod.tile.FilteredInventoryCableConnectorBlockEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = InventoryConnectorFilterMenu.class, remap = false)
abstract class ConfigureEndpointMixin {
    @Shadow private FilteredInventoryCableConnectorBlockEntity te;

    @WrapMethod(method = "clickMenuButton", remap = true)
    private boolean auram$policyChange(Player player, int button, Operation<Boolean> original) {
        if (te == null) return original.call(player, button);
        boolean allow = te.isAllowList();
        boolean keep = te.isKeepLastInSlot();
        var priority = te.getPriority();
        boolean result = original.call(player, button);
        if ((allow != te.isAllowList() || keep != te.isKeepLastInSlot() || priority != te.getPriority())
                && ((InventoryConnectorFilterMenu) (Object) this).stillValid(player)) {
            AccountingProgress.filterChanged(player);
        }
        return result;
    }
}
