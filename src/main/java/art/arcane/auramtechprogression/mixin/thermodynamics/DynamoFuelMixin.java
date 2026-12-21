package art.arcane.auramtechprogression.mixin.thermodynamics;

import art.arcane.auramtechprogression.compat.thermal.ThermodynamicsProgress;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "cofh.thermal.lib.common.block.entity.DynamoBlockEntity", remap = false)
abstract class DynamoFuelMixin {
    @Shadow protected abstract Direction getFacing();

    @Inject(method = "processTick", at = @At("RETURN"))
    private void auram$generatedEnergy(CallbackInfoReturnable<Integer> result) {
        if (result.getReturnValueI() > 0) ThermodynamicsProgress.dynamo((BlockEntity) (Object) this, result.getReturnValueI());
    }

    @ModifyExpressionValue(method = "lambda$transferRF$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/energy/IEnergyStorage;receiveEnergy(IZ)I"))
    private int auram$receivedByFluxduct(int accepted) {
        if (accepted <= 0) return accepted;
        var block = (BlockEntity) (Object) this;
        if (block.getLevel() instanceof ServerLevel level)
            ThermodynamicsProgress.energyDuct(level.getBlockEntity(block.getBlockPos().relative(getFacing())));
        return accepted;
    }
}
