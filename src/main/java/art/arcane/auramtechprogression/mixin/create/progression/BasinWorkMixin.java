package art.arcane.auramtechprogression.mixin.create.progression;

import art.arcane.auramtechprogression.compat.create.progression.CreationistProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.basin.BasinOperatingBlockEntity;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BasinOperatingBlockEntity.class, remap = false)
abstract class BasinWorkMixin {
    @WrapOperation(method = "applyBasinRecipe", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/processing/basin/BasinRecipe;apply(Lcom/simibubi/create/content/processing/basin/BasinBlockEntity;Lnet/minecraft/world/item/crafting/Recipe;)Z"))
    private boolean auram$completedBatch(BasinBlockEntity basin, Recipe<?> recipe, Operation<Boolean> original) {
        boolean worked = original.call(basin, recipe);
        if (!worked) return false;
        var tile = (BasinOperatingBlockEntity) (Object) this;
        switch (CreationistProgress.blockPath(tile)) {
            case "mechanical_mixer" -> {
                CreationistProgress.work(tile, "work/mix", 16, 2, 34);
                if (recipe.getId().toString().equals("create:mixing/brass_ingot")) {
                    CreationistProgress.work(tile, "work/brass", 21, 0, 0);
                }
            }
            case "mechanical_press" -> CreationistProgress.work(tile, "work/compact", 14, 2, 32);
            default -> {}
        }
        return true;
    }
}
