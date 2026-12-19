package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.ElectricianWorkshop;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(AbstractContainerMenu.class)
abstract class MenuClickMixin {
    @WrapMethod(method = "clicked")
    private void auram$trackWorkshopClick(int slot, int button, ClickType type, Player actor, Operation<Void> original) {
        if (actor instanceof ServerPlayer player) {
            var action = ElectricianWorkshop.beforeClick((AbstractContainerMenu) (Object) this, player);
            original.call(slot, button, type, actor);
            ElectricianWorkshop.afterClick(player, action, type);
        } else {
            original.call(slot, button, type, actor);
        }
    }
}
