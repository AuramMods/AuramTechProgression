package art.arcane.auramtechprogression.mixin.mekanism.progression;

import mekanism.api.math.FloatingLongSupplier;
import mekanism.api.recipes.cache.CachedRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.function.IntSupplier;

@Mixin(value = CachedRecipe.class, remap = false)
public interface CachedWorkAccess {
    @Accessor("onFinish") Runnable auram$completion();
    @Accessor("perTickEnergy") FloatingLongSupplier auram$energyPerTick();
    @Accessor("perTickEnergy") void auram$withEnergy(FloatingLongSupplier supplier);
    @Accessor("requiredTicks") IntSupplier auram$recipeTicks();
    @Accessor("baselineMaxOperations") IntSupplier auram$baselineOperations();
}
