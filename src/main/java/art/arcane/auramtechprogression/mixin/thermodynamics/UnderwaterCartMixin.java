package art.arcane.auramtechprogression.mixin.thermodynamics;

import art.arcane.auramtechprogression.compat.thermal.ThermodynamicsProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "cofh.thermal.locomotion.common.entity.UnderwaterMinecart", remap = false)
abstract class UnderwaterCartMixin implements art.arcane.auramtechprogression.compat.thermal.RailService.Air {
    @org.spongepowered.asm.mixin.Shadow protected int airSupply;

    public boolean auram$breathe() {
        if (airSupply <= 0) return false;
        airSupply--;
        return true;
    }

    @WrapOperation(method = "lambda$tick$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/RandomSource;m_188503_(I)I"))
    private int auram$reserve(RandomSource random, int respiration, Operation<Integer> original, Entity passenger) {
        int roll = original.call(random, respiration);
        if (!(passenger instanceof ServerPlayer player)) return roll;
        ThermodynamicsProgress.work(player, "cart/air", ThermodynamicsProgress.Activity.DIVING);
        Entity cart = (Entity) (Object) this;
        if (cart.getDeltaMovement().horizontalDistanceSqr() > 0.0001)
            ThermodynamicsProgress.work(player, "cart/travel", ThermodynamicsProgress.Activity.DIVING);
        return roll;
    }
}
