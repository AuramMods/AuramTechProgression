package art.arcane.auramtechprogression.mixin.mekanism.progression;

import mekanism.api.recipes.cache.CachedRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = CachedRecipe.class, remap = false)
public interface CachedWorkAccess {
    @Accessor("onFinish") Runnable auram$completion();
}
