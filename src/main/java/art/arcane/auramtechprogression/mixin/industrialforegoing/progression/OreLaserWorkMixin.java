package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.block.resourceproduction.tile.OreLaserBaseTile;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = OreLaserBaseTile.class, remap = false)
abstract class OreLaserWorkMixin {
    @WrapOperation(method = "onWork", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/items/ItemHandlerHelper;insertItem(Lnet/minecraftforge/items/IItemHandler;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack auram$oreResult(IItemHandler output, ItemStack ore, boolean simulate, Operation<ItemStack> original) {
        int count = ore.getCount();
        ItemStack remainder = original.call(output, ore, simulate);
        if (!simulate && remainder.getCount() < count) {
            IndustrialistProgress.work((OreLaserBaseTile) (Object) this, "laser/ore", 20, 3, 42);
        }
        return remainder;
    }
}
