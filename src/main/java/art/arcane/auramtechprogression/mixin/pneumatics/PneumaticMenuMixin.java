package art.arcane.auramtechprogression.mixin.pneumatics;

import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsMachines;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(AbstractContainerMenu.class)
abstract class PneumaticMenuMixin {
    @WrapMethod(method = "clicked")
    private void auram$observe(int slot, int button, ClickType type, Player actor, Operation<Void> original) {
        var action = actor instanceof ServerPlayer player
                ? PneumaticsMachines.observe((AbstractContainerMenu) (Object) this, player) : null;
        original.call(slot, button, type, actor);
        if (action != null) action.run();
    }
}
