package art.arcane.auramtechprogression.compat.engineer;

import net.minecraft.world.level.block.entity.BlockEntity;

/** Binds a native multiblock level to the machine that's executing work. */
public interface EngineerMachineLevel {
    BlockEntity auram$engineerMaster();

    void auram$bindEngineerMaster(BlockEntity machine);
}
