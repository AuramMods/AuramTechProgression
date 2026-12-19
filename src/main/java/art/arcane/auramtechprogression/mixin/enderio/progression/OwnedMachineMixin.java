package art.arcane.auramtechprogression.mixin.enderio.progression;

import art.arcane.auramtechprogression.compat.enderio.EnderProgress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = "com.enderio.enderio.foundation.block.entity.MachineBlockEntity", remap = false)
abstract class OwnedMachineMixin implements EnderProgress.OwnedMachine {
}
