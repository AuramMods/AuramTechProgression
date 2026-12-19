package art.arcane.auramtechprogression.mixin.pneumatics;

import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsWorkshop;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import me.desht.pneumaticcraft.common.block.entity.PressureChamberValveBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = PressureChamberValveBlockEntity.class, remap = false)
abstract class PressureChamberMixin {
    @Shadow @Final private ItemStackHandler itemsInChamber;
    @Shadow @Final ItemStackHandler craftedItems;

    @WrapOperation(method = "captureEntityItemsInChamber", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/items/ItemHandlerHelper;insertItem(Lnet/minecraftforge/items/IItemHandler;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack auram$accept(IItemHandler inventory, ItemStack stack, boolean simulate, Operation<ItemStack> original,
                                  @Local ItemEntity entity) {
        var before = PneumaticsWorkshop.snapshot(inventory);
        int offered = stack.getCount();
        var remainder = original.call(inventory, stack, simulate);
        if (!simulate) PneumaticsWorkshop.acceptedChamberItem((PressureChamberValveBlockEntity) (Object) this,
                inventory, entity, before, offered, remainder);
        return remainder;
    }

    @WrapMethod(method = "insertItemToChamber")
    private ItemStack auram$automated(ItemStack input, Operation<ItemStack> original) {
        int current = input.getCount();
        var remainder = original.call(input);
        if (current > remainder.getCount()) PneumaticsWorkshop.automatedChamberInput((PressureChamberValveBlockEntity) (Object) this);
        return remainder;
    }

    @WrapMethod(method = "processApplicableRecipes")
    private void auram$crafted(Operation<Void> original) {
        PneumaticsWorkshop.chamberRecipe((PressureChamberValveBlockEntity) (Object) this,
                itemsInChamber, craftedItems, () -> original.call());
    }
}
