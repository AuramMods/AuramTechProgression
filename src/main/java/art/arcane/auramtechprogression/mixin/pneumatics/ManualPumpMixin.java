package art.arcane.auramtechprogression.mixin.pneumatics;

import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsAdaptations;
import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.desht.pneumaticcraft.common.block.entity.ManualCompressorBlockEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ManualCompressorBlockEntity.class, remap = false)
abstract class ManualPumpMixin {
    @WrapOperation(method = "onPumpCycleStep", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/entity/player/Player;causeFoodExhaustion(F)V"))
    private void auram$reduceHunger(Player actor, float cost, Operation<Void> original) {
        int percent = PneumaticsAdaptations.benefit(actor, PneumaticsAdaptations.Perk.PUMP);
        original.call(actor, percent == 0 ? cost : cost * (percent / 100.0F));
    }

    @WrapMethod(method = "onPumpCycleStep")
    private void auram$recordPump(Player actor, Operation<Void> original) {
        var pump = (ManualCompressorBlockEntity) (Object) this;
        float before = pump.getPressure();
        original.call(actor);
        if (actor instanceof ServerPlayer player && pump.getPressure() > before) {
            PneumaticsProgress.work(player, "air/manual_cycle", 10, "pumping", 1, 20);
        }
    }
}
