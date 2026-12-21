package art.arcane.auramtechprogression.mixin.integrator;

import org.cyclops.integrateddynamics.core.evaluate.operator.OperatorBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = OperatorBase.class, remap = false)
public interface CircuitSurveyFunctionAccessor {
    @Accessor("function")
    OperatorBase.IFunction auram$function();
}
