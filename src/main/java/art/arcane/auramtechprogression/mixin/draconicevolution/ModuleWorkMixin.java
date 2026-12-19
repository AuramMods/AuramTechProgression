package art.arcane.auramtechprogression.mixin.draconicevolution;

import art.arcane.auramtechprogression.compat.draconicevolution.DraconicProgress;
import com.brandon3055.draconicevolution.api.modules.lib.ModuleGrid;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ModuleGrid.class, remap = false)
abstract class ModuleWorkMixin {
    @Shadow protected Inventory player;

    @WrapOperation(method = "cellClicked", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;shrink(I)V", remap = true))
    private void auram$moduleInstalled(ItemStack stack, int amount, Operation<Void> original,
                                       ModuleGrid.GridPos position, double x, double y, int button, ClickType click) {
        ItemStack installed = stack.copy();
        original.call(stack, amount);
        DraconicProgress.module(player.player, installed);
    }
}
