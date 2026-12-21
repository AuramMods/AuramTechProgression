package art.arcane.auramtechprogression.mixin.create.progression;

import art.arcane.auramtechprogression.compat.create.progression.TestKitchen;
import com.simibubi.create.content.kinetics.mixer.MechanicalMixerBlockEntity;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;

@Mixin(value = MechanicalMixerBlockEntity.class, remap = false)
abstract class MixerDwellMixin implements TestKitchen.Mixer {
    @Shadow protected abstract List<Recipe<?>> getMatchingRecipes();

    @Override
    public Recipe<?> auram$nextRecipe() {
        var matches = getMatchingRecipes();
        return matches.isEmpty() ? null : matches.get(0);
    }
}
