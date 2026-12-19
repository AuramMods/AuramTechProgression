package art.arcane.auramtechprogression.mixin.create.progression;

import art.arcane.auramtechprogression.compat.create.progression.CreationistProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.logistics.factoryBoard.FactoryPanelBehaviour;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = FactoryPanelBehaviour.class, remap = false)
abstract class FactoryRequestWorkMixin {
    @WrapMethod(method = "tickRequests")
    private void auram$paidFactoryRun(Operation<Void> original) {
        var panel = (FactoryPanelBehaviour) (Object) this;
        CreationistProgress.dispatch(CreationistProgress.owner(panel.blockEntity), "freight/factory", original::call);
    }
}
