package art.arcane.auramtechprogression.mixin.thermodynamics;

import art.arcane.auramtechprogression.compat.thermal.ThermodynamicsAdaptations;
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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "cofh.thermal.lib.common.block.entity.DynamoBlockEntity", remap = false)
abstract class DynamoFuelMixin {
    @Shadow protected int fuel;
    @Shadow protected int fuelMax;

    @Shadow protected abstract Direction getFacing();

    @Inject(method = "tickServer", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lcofh/thermal/lib/common/block/entity/DynamoBlockEntity;processStart()V"))
    private void auram$recoverFuel(CallbackInfo ci) {
        if (fuelMax <= 0) return;
        var player = ThermodynamicsProgress.operator((BlockEntity) (Object) this);
        int tuned = ThermodynamicsProgress.increase(fuelMax,
                ThermodynamicsAdaptations.benefit(player, ThermodynamicsAdaptations.Perk.HEAT));
        int bonus = Math.min(tuned - fuelMax, Integer.MAX_VALUE - Math.max(0, fuel));
        fuel += bonus;
        fuelMax += bonus;
    }

    @Inject(method = "processTick", at = @At("RETURN"))
    private void auram$generatedEnergy(CallbackInfoReturnable<Integer> result) {
        if (result.getReturnValueI() > 0) ThermodynamicsProgress.dynamo((BlockEntity) (Object) this);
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
