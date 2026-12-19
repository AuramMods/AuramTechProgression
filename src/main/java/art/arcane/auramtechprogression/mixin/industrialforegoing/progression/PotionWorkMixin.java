package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.block.resourceproduction.tile.PotionBrewerTile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PotionBrewerTile.class, remap = false)
abstract class PotionWorkMixin {
    @Inject(method = "brewPotions", at = @At("TAIL"))
    private void auram$completedBrew(int slot, CallbackInfo callback) {
        IndustrialistProgress.work((PotionBrewerTile) (Object) this, "work/potion", 16, 2, 30);
    }
}
