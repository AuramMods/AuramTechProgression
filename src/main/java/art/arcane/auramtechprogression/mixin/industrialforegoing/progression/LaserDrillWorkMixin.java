package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistAdaptations;
import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.block.resourceproduction.tile.LaserDrillTile;
import com.buuz135.industrial.block.tile.IndustrialWorkingTile;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LaserDrillTile.class, remap = false)
abstract class LaserDrillWorkMixin {
    @ModifyReturnValue(method = "work", at = @At("RETURN"))
    private IndustrialWorkingTile<?>.WorkAction auram$acceptedPulse(IndustrialWorkingTile<?>.WorkAction result) {
        int cost = result.getEnergyConsumed();
        if (cost <= 0) return result;
        var drill = (LaserDrillTile) (Object) this;
        IndustrialistProgress.work(drill, "laser/pulse", 14, 1, 22);
        int adjusted = IndustrialistAdaptations.laserCost(drill, cost);
        return adjusted == cost ? result : drill.new WorkAction(result.getWorkAmount(), adjusted);
    }
}
