package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.Fabrication;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import mrtjp.projectred.fabrication.engine.ICSimulationContainer;
import mrtjp.projectred.fabrication.part.FabricatedGatePart;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = FabricatedGatePart.class, remap = false)
abstract class SocketBoardMixin implements Fabrication.Live {
    @Shadow @Final private ICSimulationContainer simulationContainer;

    @Override public ICSimulationContainer auram$circuit() {
        return simulationContainer;
    }

    @WrapOperation(method = {"getOutput", "getBundledOutput"}, at = @At(value = "INVOKE",
            target = "Lmrtjp/projectred/fabrication/engine/ICSimulationContainer;getOutput(I)S"), require = 3)
    private short auram$socket(ICSimulationContainer circuit, int port, Operation<Short> original) {
        return original.call(Fabrication.output((FabricatedGatePart) (Object) this, circuit), port);
    }
}
