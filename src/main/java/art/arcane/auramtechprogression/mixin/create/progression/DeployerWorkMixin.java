package art.arcane.auramtechprogression.mixin.create.progression;

import art.arcane.auramtechprogression.compat.create.progression.CreationistProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour.TransportedResult;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.kinetics.deployer.BeltDeployerCallbacks;
import com.simibubi.create.content.kinetics.deployer.DeployerBlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BeltDeployerCallbacks.class, remap = false)
abstract class DeployerWorkMixin {
    @WrapOperation(method = "activate", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lcom/simibubi/create/content/kinetics/belt/behaviour/TransportedItemStackHandlerBehaviour;handleProcessingOnItem(Lcom/simibubi/create/content/kinetics/belt/transport/TransportedItemStack;Lcom/simibubi/create/content/kinetics/belt/behaviour/TransportedItemStackHandlerBehaviour$TransportedResult;)V"))
    private static void auram$acceptedDeployerResult(TransportedItemStackHandlerBehaviour handler, TransportedItemStack input,
                                                     TransportedResult result, Operation<Void> original,
                                                     @Local(argsOnly = true) DeployerBlockEntity deployer) {
        original.call(handler, input, result);
        CreationistProgress.work(deployer, "work/deploy", 16, 2, 32);
        for (var output : result.getOutputs()) {
            var item = BuiltInRegistries.ITEM.getKey(output.stack.getItem());
            if (item.toString().equals("create:precision_mechanism")) {
                CreationistProgress.work(deployer, "work/precision", 23, 0, 0);
                break;
            }
        }
    }
}
