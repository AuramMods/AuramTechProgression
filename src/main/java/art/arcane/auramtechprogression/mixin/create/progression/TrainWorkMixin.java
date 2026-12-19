package art.arcane.auramtechprogression.mixin.create.progression;

import art.arcane.auramtechprogression.compat.create.progression.CreationistAdaptations;
import art.arcane.auramtechprogression.compat.create.progression.CreationistProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime;
import com.simibubi.create.content.trains.station.GlobalStation;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = Train.class, remap = false)
abstract class TrainWorkMixin {
    @WrapMethod(method = "burnFuel")
    private void auram$acceptedFuel(Operation<Void> original) {
        var train = (Train) (Object) this;
        int before = train.fuelTicks;
        original.call();
        if (before > 0 || train.fuelTicks <= 0) return;
        var worker = CreationistProgress.owner(ServerLifecycleHooks.getCurrentServer(), train.owner);
        train.fuelTicks = CreationistAdaptations.fuelDuration(worker, train.fuelTicks);
        CreationistProgress.work(worker, "rail/fuel", 17, 2, 32);
    }

    @WrapMethod(method = "arriveAt")
    private void auram$scheduledArrival(GlobalStation station, Operation<Void> original) {
        var train = (Train) (Object) this;
        boolean inTransit = train.runtime.state == ScheduleRuntime.State.IN_TRANSIT && train.runtime.ticksInTransit > 0;
        original.call(station);
        if (inTransit && train.runtime.state == ScheduleRuntime.State.POST_TRANSIT) {
            var worker = CreationistProgress.owner(ServerLifecycleHooks.getCurrentServer(), train.owner);
            CreationistProgress.work(worker, "rail/arrival", 26, 3, 36);
        }
    }
}
