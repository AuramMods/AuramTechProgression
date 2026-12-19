package art.arcane.auramtechprogression.mixin.mekanism.progression;

import art.arcane.auramtechprogression.compat.mekanism.MekanistProgress;
import mekanism.common.tile.machine.TileEntityDigitalMiner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TileEntityDigitalMiner.class, remap = false)
abstract class MinerWorkMixin {
    @Inject(method = "tryMineBlock", at = @At(value = "INVOKE",
            target = "Lmekanism/common/tile/machine/TileEntityDigitalMiner;add(Ljava/util/List;)V", shift = At.Shift.AFTER))
    private void auram$minedForOwner(CallbackInfo ci) {
        MekanistProgress.mined((TileEntityDigitalMiner) (Object) this);
    }
}
