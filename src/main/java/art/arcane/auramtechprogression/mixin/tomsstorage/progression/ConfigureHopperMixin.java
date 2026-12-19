package art.arcane.auramtechprogression.mixin.tomsstorage.progression;

import art.arcane.auramtechprogression.compat.accounting.AccountingProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.tom.storagemod.block.BasicInventoryHopperBlock;
import com.tom.storagemod.tile.BasicInventoryHopperBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BasicInventoryHopperBlock.class, remap = false)
abstract class ConfigureHopperMixin {
    @WrapOperation(method = "use", remap = true, at = @At(value = "INVOKE", remap = false,
            target = "Lcom/tom/storagemod/tile/BasicInventoryHopperBlockEntity;setFilter(Lnet/minecraft/world/item/ItemStack;)V",
            ordinal = 0))
    private void auram$setOperator(BasicInventoryHopperBlockEntity hopper, ItemStack filter, Operation<Void> original,
                                    @Local(argsOnly = true) Player player) {
        original.call(hopper, filter);
        AccountingProgress.configureHopper(hopper, player);
    }
}
