package art.arcane.auramtechprogression.mixin.projecte.progression;

import art.arcane.auramtechprogression.compat.projecte.HeatSink;
import moze_intel.projecte.gameObjs.block_entities.CollectorMK1BlockEntity;
import moze_intel.projecte.gameObjs.block_entities.CondenserBlockEntity;
import moze_intel.projecte.gameObjs.block_entities.CondenserMK2BlockEntity;
import moze_intel.projecte.gameObjs.block_entities.EmcBlockEntity;
import net.minecraftforge.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = {CollectorMK1BlockEntity.class, CondenserBlockEntity.class, CondenserMK2BlockEntity.class}, remap = false)
abstract class HeatCutoffMixin {
    @Inject(method = {"condense", "updateEmc"}, at = @At("HEAD"), cancellable = true, require = 1)
    private void auram$cutoff(CallbackInfo callback) {
        if (ModList.get().isLoaded("aurameconomy") && HeatSink.blocked((EmcBlockEntity) (Object) this)) callback.cancel();
    }
}
