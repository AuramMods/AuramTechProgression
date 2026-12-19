package art.arcane.auramtechprogression.mixin.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerAdaptations;
import art.arcane.auramtechprogression.compat.engineer.EngineerProgress;
import blusunrize.immersiveengineering.api.energy.MutableEnergyStorage;
import blusunrize.immersiveengineering.common.blocks.metal.ClocheBlockEntity;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ClocheBlockEntity.class, remap = false)
abstract class ClocheWorkMixin {
    @Shadow private float growth;

    @ModifyExpressionValue(method = "tickServer", at = @At(value = "INVOKE", target = "Ljava/lang/Double;doubleValue()D"))
    private double auram$growthPerPaidTick(double growthRate) {
        var cloche = (ClocheBlockEntity) (Object) this;
        int bonus = EngineerAdaptations.benefit(EngineerProgress.owner(cloche), EngineerAdaptations.Perk.CLOCHE);
        return bonus == 0 ? growthRate : growthRate * (1 + bonus / 100.0);
    }

    @WrapOperation(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lblusunrize/immersiveengineering/api/energy/MutableEnergyStorage;extractEnergy(IZ)I", ordinal = 1))
    private int auram$recordHarvest(MutableEnergyStorage energy, int request, boolean simulate, Operation<Integer> vanilla) {
        int paid = vanilla.call(energy, request, simulate);
        // This branch resets growth only after the full crop was inserted.
        if (paid == request && growth == 0) {
            var owner = EngineerProgress.owner((ClocheBlockEntity) (Object) this);
            EngineerProgress.work(owner, "work/cloche", 12, "cloche", 1, 14);
        }
        return paid;
    }

    @Inject(method = "canUseGui", at = @At("RETURN"))
    private void auram$adoptCloche(Player player, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            var cloche = (ClocheBlockEntity) (Object) this;
            EngineerProgress.establishOwner(cloche.getGuiMaster(), player);
        }
    }
}
