package art.arcane.auramtechprogression.mixin.tomsstorage.progression;

import art.arcane.auramtechprogression.compat.accounting.AccountingProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.tom.storagemod.gui.AbstractFilteredMenu;
import com.tom.storagemod.gui.LevelEmitterMenu;
import com.tom.storagemod.tile.LevelEmitterBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = LevelEmitterMenu.class, remap = false)
abstract class ConfigureEmitterMixin extends AbstractFilteredMenu {
    @Shadow private LevelEmitterBlockEntity te;

    protected ConfigureEmitterMixin(MenuType<?> type, int id, Inventory inventory) {
        super(type, id, inventory);
    }

    @WrapMethod(method = "receive")
    private void auram$configured(CompoundTag message, Operation<Void> original) {
        original.call(message);
        if (te != null && !te.getFilter().isEmpty() && message.contains("count") && te.stillValid(pinv.player)) {
            AccountingProgress.configureEmitter(te, pinv.player);
        }
    }
}
