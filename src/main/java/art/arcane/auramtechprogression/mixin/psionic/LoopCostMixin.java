package art.arcane.auramtechprogression.mixin.psionic;

import art.arcane.auramtechprogression.compat.psionic.PsionicAdaptations;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import vazkii.psi.common.core.handler.PlayerDataHandler.PlayerData;

import java.lang.ref.WeakReference;

@Mixin(value = PlayerData.class, remap = false)
abstract class LoopCostMixin {
    @Shadow public int loopcastAmount;
    @Shadow @Final public WeakReference<Player> playerWR;

    @ModifyVariable(method = "deductPsi(IIZ)V", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 1)
    private int auram$nativeRepairCost(int cost) {
        return PsionicAdaptations.repairCost(playerWR.get(), cost);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lvazkii/psi/common/core/handler/PlayerDataHandler$PlayerData;deductPsi(IIZ)V"), require = 1)
    private void auram$stabilizeLoop(PlayerData data, int cost, int cooldown, boolean sync, Operation<Void> original) {
        Player player = playerWR.get();
        if (player != null) cost = PsionicAdaptations.loopCost(player, data, loopcastAmount, cost);
        original.call(data, cost, cooldown, sync);
    }
}
