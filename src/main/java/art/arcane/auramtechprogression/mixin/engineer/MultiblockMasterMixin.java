package art.arcane.auramtechprogression.mixin.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerMachineLevel;
import blusunrize.immersiveengineering.api.multiblocks.blocks.MultiblockRegistration;
import blusunrize.immersiveengineering.api.multiblocks.blocks.env.IMultiblockLevel;
import blusunrize.immersiveengineering.api.multiblocks.blocks.registry.MultiblockBlockEntityMaster;
import blusunrize.immersiveengineering.common.blocks.multiblocks.blockimpl.MultiblockBEHelperMaster;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MultiblockBEHelperMaster.class, remap = false)
abstract class MultiblockMasterMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void auram$bindWorkshop(MultiblockBlockEntityMaster<?> blockEntity, MultiblockRegistration<?> type,
                                    CallbackInfo ci) {
        var helper = (MultiblockBEHelperMaster<?>) (Object) this;
        IMultiblockLevel level = helper.getContext().getLevel();
        ((EngineerMachineLevel) level).auram$bindEngineerMaster(blockEntity);
    }
}
