package art.arcane.auramtechprogression.mixin.projecte.progression;

import art.arcane.auramtechprogression.compat.projecte.EquivalenceProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import moze_intel.projecte.gameObjs.items.PhilosophersStone;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PhilosophersStone.class)
abstract class StoneMixin {
    @WrapOperation(method = "useOn", at = @At(value = "INVOKE", remap = false, target =
            "Lmoze_intel/projecte/utils/PlayerHelper;checkedReplaceBlock(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean auram$converted(ServerPlayer player, BlockPos pos, BlockState target, Operation<Boolean> original) {
        var before = player.serverLevel().getBlockState(pos);
        boolean changed = original.call(player, pos, target);
        if (changed && before != player.serverLevel().getBlockState(pos))
            EquivalenceProgress.work(player, "field/transmute", 9, "transmute", 1, 12);
        return changed;
    }
}
