package art.arcane.auramtechprogression.mixin.mekanism.progression;

import art.arcane.auramtechprogression.compat.mekanism.MinerStencil;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import mekanism.common.content.miner.MinerFilter;
import mekanism.common.tile.machine.TileEntityDigitalMiner;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.List;

@Mixin(value = TileEntityDigitalMiner.class, remap = false)
abstract class MinerWorkMixin {
    @Shadow private Long2ObjectMap<BitSet> oresToMine;
    @Shadow private int cachedToMine;
    @Unique private ArrayDeque<MinerStencil.Phase> auram$queue;
    @Unique private MinerStencil.Phase auram$current;

    @Inject(method = "onUpdateServer", at = @At("HEAD"))
    private void auram$pauseStencil(CallbackInfo callback) {
        var miner = (TileEntityDigitalMiner) (Object) this;
        if (miner.isRunning() && MinerStencil.present(miner) && !MinerStencil.allowed(miner)) miner.stop();
    }

    @Inject(method = "canMine", at = @At("HEAD"), cancellable = true)
    private void auram$checkSite(BlockState state, BlockPos pos, CallbackInfoReturnable<Boolean> result) {
        var miner = (TileEntityDigitalMiner) (Object) this;
        if (auram$current != null && !MinerStencil.canMine(miner, pos)) result.setReturnValue(false);
    }

    @WrapOperation(method = "tryMineBlock", at = @At(value = "INVOKE",
            target = "Lmekanism/common/tile/machine/TileEntityDigitalMiner;add(Ljava/util/List;)V"))
    private void auram$minedForOwner(TileEntityDigitalMiner miner, List<ItemStack> stacks, Operation<Void> original) {
        original.call(miner, stacks);
        MinerStencil.mined(miner, stacks);
    }

    @WrapMethod(method = "tryMineBlock")
    private void auram$restrictSearch(Operation<Void> original) {
        var miner = (TileEntityDigitalMiner) (Object) this;
        if (!MinerStencil.present(miner)) {
            auram$current = null;
            auram$queue = null;
            original.call();
            return;
        }
        if (!MinerStencil.allowed(miner)) return;
        if (auram$current == null || oresToMine != auram$current.targets()) {
            auram$queue = MinerStencil.queue(miner, oresToMine);
            cachedToMine = auram$queue.stream().flatMap(phase -> phase.targets().values().stream()).mapToInt(BitSet::cardinality).sum();
            auram$current = auram$queue.poll();
            if (auram$current == null) {
                oresToMine = it.unimi.dsi.fastutil.longs.Long2ObjectMaps.emptyMap();
                return;
            }
            oresToMine = auram$current.targets();
        }
        original.call();
        if (oresToMine.isEmpty() && !auram$queue.isEmpty()) {
            auram$current = auram$queue.remove();
            oresToMine = auram$current.targets();
        }
    }

    @ModifyArg(method = "tryMineBlock", at = @At(value = "INVOKE", target = "Lmekanism/common/tile/machine/TileEntityDigitalMiner;setReplace(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lmekanism/common/content/miner/MinerFilter;)Z"), index = 2)
    private MinerFilter<?> auram$filler(MinerFilter<?> filter) {
        return MinerStencil.replacement(auram$current, filter);
    }

    @Inject(method = "isReplaceTarget", at = @At("HEAD"), cancellable = true)
    private void auram$acceptFiller(Item item, CallbackInfoReturnable<Boolean> result) {
        if (MinerStencil.filler((TileEntityDigitalMiner) (Object) this, item)) result.setReturnValue(true);
    }
}
