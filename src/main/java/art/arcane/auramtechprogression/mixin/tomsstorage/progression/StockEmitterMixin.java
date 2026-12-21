package art.arcane.auramtechprogression.mixin.tomsstorage.progression;

import art.arcane.auramtechprogression.compat.accounting.StockBand;
import art.arcane.auramtechprogression.compat.accounting.AccountingProgress;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Shadow;
import com.tom.storagemod.tile.LevelEmitterBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LevelEmitterBlockEntity.class, remap = false)
abstract class StockEmitterMixin {
    @Shadow private LazyOptional<IItemHandler> top;

    @ModifyExpressionValue(method = "updateServer", at = @At(value = "FIELD",
            target = "Lcom/tom/storagemod/tile/LevelEmitterBlockEntity;count:I"))
    private int auram$releaseBand(int threshold) {
        var emitter = (LevelEmitterBlockEntity) (Object) this;
        return StockBand.threshold(emitter, threshold, top.orElse(null));
    }

    @WrapOperation(method = "updateServer", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean auram$changedSignal(Level level, BlockPos pos, BlockState state, int flags, Operation<Boolean> original) {
        boolean changed = original.call(level, pos, state, flags);
        if (changed) {
            var emitter = (LevelEmitterBlockEntity) (Object) this;
            if (!emitter.getFilter().isEmpty() && !StockBand.managed(emitter)) AccountingProgress.signalChanged(emitter);
        }
        return changed;
    }
}
