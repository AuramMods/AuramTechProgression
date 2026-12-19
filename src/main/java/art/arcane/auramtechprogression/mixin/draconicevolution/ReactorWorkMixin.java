package art.arcane.auramtechprogression.mixin.draconicevolution;

import art.arcane.auram.compat.adapt.GameplaySkillXp;
import art.arcane.auramtechprogression.compat.draconicevolution.DraconicProgress;
import codechicken.lib.data.MCDataInput;
import com.brandon3055.draconicevolution.blocks.reactor.tileentity.TileReactorCore;
import com.brandon3055.draconicevolution.blocks.reactor.tileentity.TileReactorCore.ReactorState;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = TileReactorCore.class, remap = false)
abstract class ReactorWorkMixin {
    private static final String OPERATOR = "auram.draconic.reactor.operator";
    private static final String RUN_TICKS = "auram.draconic.reactor.run_ticks";

    @WrapMethod(method = "receivePacketFromClient")
    private void auram$reactorOperation(MCDataInput packet, ServerPlayer player, int id, Operation<Void> original) {
        TileReactorCore reactor = (TileReactorCore) (Object) this;
        ReactorState before = reactor.reactorState.get();
        original.call(packet, player, id);
        if (!GameplaySkillXp.eligible(player) || before == reactor.reactorState.get()) return;
        if (reactor.reactorState.get() == ReactorState.WARMING_UP) {
            DraconicProgress.work(player, "reactor/warm", 22);
        } else if (reactor.reactorState.get() == ReactorState.RUNNING) {
            var data = reactor.getPersistentData();
            data.putUUID(OPERATOR, player.getUUID());
            data.putInt(RUN_TICKS, 0);
            reactor.setChanged();
            DraconicProgress.repeat(player, "reactor/run", 33, 5, 25);
        }
    }

    @WrapMethod(method = "updateCoreLogic")
    private void auram$reactorCycle(Operation<Void> original) {
        TileReactorCore reactor = (TileReactorCore) (Object) this;
        ReactorState before = reactor.reactorState.get();
        original.call();
        if (!(reactor.getLevel() instanceof ServerLevel level)) return;
        var data = reactor.getPersistentData();
        if (!data.hasUUID(OPERATOR)) return;
        int elapsed = data.getInt(RUN_TICKS);
        ReactorState after = reactor.reactorState.get();
        if (before == ReactorState.RUNNING && after == ReactorState.RUNNING && elapsed < 600) {
            data.putInt(RUN_TICKS, elapsed + 1);
            if (elapsed == 599) reactor.setChanged();
            return;
        }
        if (after == ReactorState.COLD && before == ReactorState.COOLING && elapsed >= 600) {
            DraconicProgress.workOnReturn(level.getServer(), data.getUUID(OPERATOR), "reactor/safe_stop", 42);
        }
        if (after == ReactorState.COLD || after == ReactorState.INVALID || after == ReactorState.BEYOND_HOPE) {
            data.remove(OPERATOR);
            data.remove(RUN_TICKS);
            reactor.setChanged();
        }
    }
}
