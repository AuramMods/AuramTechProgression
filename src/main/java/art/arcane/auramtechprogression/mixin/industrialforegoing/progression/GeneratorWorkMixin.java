package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.block.generator.tile.BiofuelGeneratorTile;
import com.buuz135.industrial.block.generator.tile.MycelialReactorTile;
import com.buuz135.industrial.block.generator.tile.PitifulGeneratorTile;
import com.hrznstudio.titanium.block.tile.GeneratorTile;
import com.hrznstudio.titanium.component.energy.EnergyStorageComponent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = GeneratorTile.class, remap = false)
abstract class GeneratorWorkMixin {
    @WrapOperation(method = "lambda$new$3", at = @At(value = "INVOKE",
            target = "Lcom/hrznstudio/titanium/component/energy/EnergyStorageComponent;setEnergyStored(I)V"))
    private void auram$generatedEnergy(EnergyStorageComponent<?> energy, int target, Operation<Void> original) {
        int before = energy.getEnergyStored();
        original.call(energy, target);
        if (energy.getEnergyStored() <= before) return;
        if ((Object) this instanceof MycelialReactorTile reactor) {
            IndustrialistProgress.work(reactor, "power/reactor", 30, 3, 36);
        } else if ((Object) this instanceof BiofuelGeneratorTile generator) {
            IndustrialistProgress.work(generator, "power/burn_biofuel", 17, 2, 30);
        } else if ((Object) this instanceof PitifulGeneratorTile generator) {
            IndustrialistProgress.work(generator, "power/pitiful", 12, 1, 22);
        }
    }
}
