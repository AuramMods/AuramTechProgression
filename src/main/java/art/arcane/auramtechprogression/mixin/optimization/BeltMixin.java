package art.arcane.auramtechprogression.mixin.optimization;

import art.arcane.auramtechprogression.compat.satiscraftory.OptimizationAdaptations;
import art.arcane.auramtechprogression.compat.satiscraftory.OptimizationProgress;
import art.arcane.satiscraftory.block.entity.ConveyorBlockEntity;
import art.arcane.satiscraftory.data.route.BeltRouteMode;
import art.arcane.satiscraftory.interaction.BeltTargeting;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ConveyorBlockEntity.class)
abstract class BeltMixin {
    @Unique private ServerPlayer auram$breakingPlayer;
    @Unique private int auram$salvageRemaining;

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

    @WrapMethod(method = "destroyAt", remap = false)
    private boolean auram$personalDismantle(ServerPlayer player, Vec3 location, Operation<Boolean> original) {
        var previous = auram$breakingPlayer;
        int budget = auram$salvageRemaining;
        auram$breakingPlayer = player;
        auram$salvageRemaining = OptimizationAdaptations.benefit(player, OptimizationAdaptations.Perk.SALVAGE);
        try {
            boolean broken = original.call(player, location);
            if (broken && ((ConveyorBlockEntity) (Object) this).isRemoved())
                OptimizationProgress.work(player, "belt/dismantle", 9, "maintenance", 1, 10);
            return broken;
        } finally {
            auram$breakingPlayer = previous;
            auram$salvageRemaining = budget;
        }
    }

    @WrapOperation(method = "dropContents", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean auram$salvageCargo(Level level, Entity entity, Operation<Boolean> original) {
        if (auram$breakingPlayer != null && auram$salvageRemaining > 0 && entity instanceof ItemEntity drop) {
            var cargo = drop.getItem();
            int offered = Math.min(cargo.getCount(), auram$salvageRemaining);
            var inventory = new PlayerMainInvWrapper(auram$breakingPlayer.getInventory());
            var unused = ItemHandlerHelper.insertItemStacked(inventory, cargo.copyWithCount(offered), false);
            int accepted = offered - unused.getCount();
            auram$salvageRemaining -= accepted;
            if (accepted == cargo.getCount()) return true;
            if (accepted > 0) drop.setItem(cargo.copyWithCount(cargo.getCount() - accepted));
        }
        return original.call(level, entity);
    }
}
