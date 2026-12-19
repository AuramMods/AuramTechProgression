package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistAdaptations;
import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.block.transportstorage.transporter.TransporterItemType;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = TransporterItemType.class, remap = false)
abstract class ItemTransportWorkMixin {
    @ModifyExpressionValue(method = "lambda$update$1", at = @At(value = "INVOKE",
            target = "Lcom/buuz135/industrial/block/transportstorage/transporter/TransporterItemType;getEfficiency()F"))
    private float auram$batchSize(float efficiency) {
        return ((TransporterItemType) (Object) this).getContainer() instanceof BlockEntity tile
                ? IndustrialistAdaptations.freight(tile, efficiency) : efficiency;
    }

    @WrapOperation(method = "lambda$update$1", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraftforge/items/ItemHandlerHelper;insertItem(Lnet/minecraftforge/items/IItemHandler;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack auram$deliveredItems(IItemHandler destination, ItemStack items, boolean simulate,
                                          Operation<ItemStack> original) {
        int offered = items.getCount();
        ItemStack remainder = original.call(destination, items, simulate);
        if (!simulate && remainder.getCount() < offered
                && ((TransporterItemType) (Object) this).getContainer() instanceof BlockEntity tile) {
            IndustrialistProgress.work(tile, "transport/items", 16, 2, 30);
        }
        return remainder;
    }
}
