package art.arcane.auramtechprogression.mixin.create.progression;

import art.arcane.auramtechprogression.compat.create.progression.CreationistAdaptations;
import art.arcane.auramtechprogression.compat.create.progression.CreationistProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = SchematicannonBlockEntity.class, remap = false)
abstract class SchematicWorkMixin {
    @Shadow private int printerCooldown;

    @WrapMethod(method = "tickPrinter")
    private void auram$paidShot(Operation<Void> original) {
        var cannon = (SchematicannonBlockEntity) (Object) this;
        int fuelBefore = cannon.remainingFuel;
        int queuedBefore = cannon.flyingBlocks.size();
        original.call();
        if (!cannon.hasCreativeCrate && cannon.flyingBlocks.size() > queuedBefore && cannon.remainingFuel < fuelBefore) {
            printerCooldown = CreationistAdaptations.shotDelay(cannon, printerCooldown);
            if (cannon.statusMsg.equals("placing")) {
                CreationistProgress.work(cannon, "build/paid_shot", 21, 2, 34);
            }
        }
    }
}
