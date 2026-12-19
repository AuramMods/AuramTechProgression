package art.arcane.auramtechprogression.mixin.optimization;

import art.arcane.auramtechprogression.compat.satiscraftory.OptimizationAdaptations;
import art.arcane.auramtechprogression.compat.satiscraftory.OptimizationProgress;
import art.arcane.satiscraftory.interaction.BeltInteractions;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BeltInteractions.class)
abstract class BeltInteractionMixin {
    @WrapOperation(method = "tickPlayer", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/block/state/BlockState;getDestroyProgress(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F"))
    private static float auram$quickRelease(BlockState state, Player actor, BlockGetter level, BlockPos pos,
                                            Operation<Float> original) {
        float rate = original.call(state, actor, level, pos);
        int boost = OptimizationAdaptations.benefit(actor, OptimizationAdaptations.Perk.RELEASE);
        return boost == 0 ? rate : rate * ((100 + boost) / 100F);
    }

    @WrapOperation(method = "swapTier", remap = false, at = @At(value = "INVOKE", remap = false, target =
            "Lart/arcane/satiscraftory/item/ConveyorItem;useForTierSwap(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Z"))
    private static boolean auram$paidSwap(Player actor, InteractionHand hand, BlockHitResult hit, Operation<Boolean> original) {
        boolean done = original.call(actor, hand, hit);
        if (done && actor instanceof ServerPlayer player) OptimizationProgress.work(player, "belt/swap", 9, "maintenance", 1, 10);
        return done;
    }
}
