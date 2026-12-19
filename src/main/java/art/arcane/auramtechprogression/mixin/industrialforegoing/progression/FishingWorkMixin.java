package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.block.resourceproduction.tile.MarineFisherTile;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = MarineFisherTile.class, remap = false)
abstract class FishingWorkMixin {
    @WrapOperation(method = "lambda$work$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/items/ItemHandlerHelper;insertItem(Lnet/minecraftforge/items/IItemHandler;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack auram$landedCatch(IItemHandler output, ItemStack ore, boolean simulate, Operation<ItemStack> original) {
        int count = ore.getCount();
        ItemStack remainder = original.call(output, ore, simulate);
        if (!simulate && remainder.getCount() < count) {
            IndustrialistProgress.work((MarineFisherTile) (Object) this, "work/fish", 15, 2, 30);
        }
        return remainder;
    }
}
