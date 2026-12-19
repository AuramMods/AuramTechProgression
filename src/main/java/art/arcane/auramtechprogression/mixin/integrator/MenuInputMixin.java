package art.arcane.auramtechprogression.mixin.integrator;

import art.arcane.auramtechprogression.compat.integrator.IntegratorMenus;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(AbstractContainerMenu.class)
abstract class MenuInputMixin {
    @WrapMethod(method = "clicked")
    private void auram$observe(int slot, int button, ClickType type, Player actor, Operation<Void> original) {
        var observation = actor instanceof ServerPlayer player
                ? IntegratorMenus.observe((AbstractContainerMenu)(Object)this, player) : null;
        original.call(slot, button, type, actor);
        if (observation != null) observation.run();
    }
}
