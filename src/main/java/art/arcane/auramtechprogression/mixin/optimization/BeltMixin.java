package art.arcane.auramtechprogression.mixin.optimization;

import art.arcane.auramtechprogression.compat.satiscraftory.OptimizationProgress;
import art.arcane.auramtechprogression.compat.satiscraftory.BeltCrew;
import net.minecraft.world.level.Level;
import art.arcane.satiscraftory.block.entity.ConveyorBlockEntity;
import art.arcane.satiscraftory.data.route.BeltRouteMode;
import art.arcane.satiscraftory.interaction.BeltTargeting;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ConveyorBlockEntity.class)
abstract class BeltMixin {
    @Inject(method = "dropContents", at = @At("HEAD"), cancellable = true, remap = false)
    private void auram$lift(Level level, CallbackInfo callback) {
        if (BeltCrew.capture((ConveyorBlockEntity) (Object) this)) callback.cancel();
    }

    @Inject(method = "setEndData", at = @At("RETURN"), remap = false)
    private void auram$installedMode(BlockPos end, Direction facing, BeltRouteMode mode, CallbackInfo ci) {
        var belt = (ConveyorBlockEntity) (Object) this;
        belt.getPersistentData().putString(OptimizationProgress.ROUTE_MODE, mode.id());
        belt.setChanged();
    }

    @ModifyReturnValue(method = "pickUpItem", at = @At("RETURN"), remap = false)
    private boolean auram$pickedUp(boolean picked, ServerPlayer player, long itemId, BeltTargeting.Ray ray) {
        if (picked) OptimizationProgress.work(player, "belt/pickup", 8, "maintenance", 1, 10);
        return picked;
    }

    @ModifyReturnValue(method = "destroyAt", at = @At("RETURN"), remap = false)
    private boolean auram$dismantled(boolean broken, ServerPlayer player, Vec3 location) {
        if (broken && ((ConveyorBlockEntity) (Object) this).isRemoved())
            OptimizationProgress.work(player, "belt/dismantle", 9, "maintenance", 1, 10);
        return broken;
    }
}
