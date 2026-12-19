package art.arcane.auramtechprogression.mixin.create.progression;

import art.arcane.auramtechprogression.compat.create.progression.CreationistProgress;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.simibubi.create.content.kinetics.crafter.MechanicalCrafterBlockEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = MechanicalCrafterBlockEntity.class, remap = false)
abstract class CrafterWorkMixin {
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/kinetics/crafter/RecipeGridHandler;tryToApplyRecipe(Lnet/minecraft/world/level/Level;Lcom/simibubi/create/content/kinetics/crafter/RecipeGridHandler$GroupedItems;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack auram$formedResult(ItemStack result) {
        if (result != null && !result.isEmpty()) {
            CreationistProgress.work((MechanicalCrafterBlockEntity) (Object) this, "work/craft", 19, 2, 34);
        }
        return result;
    }
}
