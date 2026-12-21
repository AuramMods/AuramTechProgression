package art.arcane.auramtechprogression.mixin.nuclear;

import nc.multiblock.fission.FissionPartBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = FissionPartBlock.class, remap = false)
public interface FissionPartAccess {
    @Accessor("role") FissionPartBlock.Role auram$role();
}
