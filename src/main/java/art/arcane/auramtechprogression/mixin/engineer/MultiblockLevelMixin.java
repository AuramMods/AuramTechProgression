package art.arcane.auramtechprogression.mixin.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerMachineLevel;
import blusunrize.immersiveengineering.common.blocks.multiblocks.blockimpl.MultiblockLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = MultiblockLevel.class, remap = false)
abstract class MultiblockLevelMixin implements EngineerMachineLevel {
    @Unique private BlockEntity auram$engineerMaster;

    @Override
    public BlockEntity auram$engineerMaster() {
        return auram$engineerMaster;
    }

    @Override
    public void auram$bindEngineerMaster(BlockEntity machine) {
        auram$engineerMaster = machine;
    }
}
