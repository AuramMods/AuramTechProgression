package art.arcane.auramtechprogression.mixin.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerProgress;
import blusunrize.immersiveengineering.api.excavator.MineralMix;
import blusunrize.immersiveengineering.api.excavator.MineralVein;
import blusunrize.immersiveengineering.api.multiblocks.blocks.env.IMultiblockLevel;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.BucketWheelLogic;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.ExcavatorLogic;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ExcavatorLogic.class, remap = false)
abstract class ExcavatorWorkMixin {
    @WrapOperation(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lblusunrize/immersiveengineering/common/blocks/multiblocks/logic/ExcavatorLogic;fillBucket(Lblusunrize/immersiveengineering/api/excavator/MineralVein;Lblusunrize/immersiveengineering/api/excavator/MineralMix;Lnet/minecraft/core/BlockPos;Lblusunrize/immersiveengineering/common/blocks/multiblocks/logic/BucketWheelLogic$State;ILblusunrize/immersiveengineering/api/multiblocks/blocks/env/IMultiblockLevel;)Z"))
    private boolean auram$recordVeinWork(ExcavatorLogic machine, MineralVein vein, MineralMix mineral, BlockPos wheelPos,
                                         BucketWheelLogic.State wheel, int slot, IMultiblockLevel level,
                                         Operation<Boolean> vanilla) {
        boolean filled = vanilla.call(machine, vein, mineral, wheelPos, wheel, slot, level);
        if (filled && !wheel.digStacks.get(slot).isEmpty()) {
            var owner = EngineerProgress.owner(EngineerProgress.master(level));
            EngineerProgress.work(owner, "work/excavator", 16, "heavy_work", 2, 18);
        }
        return filled;
    }
}
