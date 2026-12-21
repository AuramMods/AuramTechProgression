package art.arcane.auramtechprogression.mixin.create.progression;

import art.arcane.auramtechprogression.compat.create.progression.CreationistProgress;
import art.arcane.auramtechprogression.compat.create.progression.FlagStop;
import art.arcane.auramtechprogression.compat.create.progression.RailheadRecall;
import art.arcane.auramtechprogression.compat.create.progression.RailheadTrack;
import art.arcane.auramtechprogression.compat.create.progression.SprayBar;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.DimensionPalette;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime;
import com.simibubi.create.content.trains.station.GlobalStation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.UUID;

@Mixin(value = Train.class, remap = false)
abstract class TrainWorkMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/schedule/ScheduleRuntime;tick(Lnet/minecraft/world/level/Level;)V"))
    private void auram$signal(ScheduleRuntime schedule, Level level, Operation<Void> original) {
        if (level.isClientSide || !FlagStop.holdSchedule((Train) (Object) this, level.getServer())) original.call(schedule, level);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void auram$checkRecall(Level level, CallbackInfo callback) {
        if (!level.isClientSide) RailheadRecall.check((Train) (Object) this, level.getServer());
    }

    @Inject(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/entity/Train;tickPassiveSlowdown()V"))
    private void auram$extendTrack(Level level, CallbackInfo callback) {
        if (!level.isClientSide) {
            RailheadTrack.advance((Train) (Object) this, level.getServer());
            SprayBar.waterCrops((Train) (Object) this, level.getServer());
        }
    }

    @Inject(method = "write", at = @At("RETURN"))
    private void auram$saveRecall(DimensionPalette dimensions, CallbackInfoReturnable<CompoundTag> callback) {
        RailheadRecall.save((Train) (Object) this, callback.getReturnValue());
        FlagStop.save((Train) (Object) this, callback.getReturnValue());
    }

    @Inject(method = "read", at = @At("RETURN"))
    private static void auram$readRecall(CompoundTag tag, Map<UUID, TrackGraph> graphs, DimensionPalette dimensions,
                                         CallbackInfoReturnable<Train> callback) {
        RailheadRecall.load(callback.getReturnValue(), tag);
        FlagStop.load(callback.getReturnValue(), tag);
    }

    @WrapMethod(method = "burnFuel")
    private void auram$acceptedFuel(Operation<Void> original) {
        var train = (Train) (Object) this;
        int before = train.fuelTicks;
        original.call();
        if (before > 0 || train.fuelTicks <= 0 || FlagStop.active(train) || RailheadRecall.active(train)) return;
        var worker = CreationistProgress.owner(ServerLifecycleHooks.getCurrentServer(), train.owner);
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
