package art.arcane.auramtechprogression.mixin.pneumatics;

import art.arcane.auramtechprogression.compat.pneumatics.PumpCycle;
import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import me.desht.pneumaticcraft.common.block.entity.ManualCompressorBlockEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = ManualCompressorBlockEntity.class, remap = false)
abstract class ManualPumpMixin {
    @Unique private final PumpCycle auram$cycle = new PumpCycle();

    @WrapMethod(method = "onPumpCycleStep")
    private void auram$recordPump(Player actor, Operation<Void> original) {
        var pump = (ManualCompressorBlockEntity) (Object) this;
        int progress = pump.pumpCycleProgress;
        float before = pump.getPressure();
        original.call(actor);
        if (actor instanceof ServerPlayer player && auram$cycle.step(player.getUUID(), progress,
                pump.pumpCycleProgress, pump.getPressure() > before)) {
            PneumaticsProgress.work(player, "air/manual_cycle", 10, "pumping", 1, 20);
        }
    }
}
