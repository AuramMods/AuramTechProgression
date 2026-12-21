package art.arcane.auramtechprogression.mixin.integrator;

import org.cyclops.integrateddynamics.api.evaluate.variable.IValue;
import org.cyclops.integrateddynamics.core.part.aspect.LazyAspectVariable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = LazyAspectVariable.class, remap = false)
public interface CircuitSurveyReadingAccessor {
    @Accessor("value")
    IValue auram$lastReading();
}
