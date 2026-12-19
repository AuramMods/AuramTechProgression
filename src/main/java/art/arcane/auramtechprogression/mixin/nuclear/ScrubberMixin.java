package art.arcane.auramtechprogression.mixin.nuclear;

import art.arcane.auramtechprogression.compat.nuclear.NuclearAdaptations;
import art.arcane.auramtechprogression.compat.nuclear.NuclearWorkshop;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import nc.processor.RadiationScrubber;
import nc.recipe.ScrubberRecipe;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RadiationScrubber.class, remap = false)
abstract class ScrubberMixin {
    @WrapMethod(method = "reserveRecipe")
    private ScrubberRecipe auram$reserve(Level level, Operation<ScrubberRecipe> original) {
        var reserved = NuclearWorkshop.reserve((RadiationScrubber) (Object) this);
        var recipe = original.call(level);
        if (recipe != null) reserved.run();
        return recipe;
    }

    @WrapOperation(method = "process", at = @At(value = "INVOKE", target = "Lnc/recipe/ScrubberRecipe;power()I"))
    private int auram$draw(ScrubberRecipe recipe, Operation<Integer> original) {
        return NuclearWorkshop.cost((RadiationScrubber) (Object) this, NuclearAdaptations.Perk.SCRUBBER, original.call(recipe));
    }

    @Inject(method = "process", at = @At(value = "INVOKE", target = "Lnc/processor/RadiationScrubber;clearBatch()V"))
    private void auram$finished(CallbackInfoReturnable<Boolean> callback) {
        var machine = (RadiationScrubber) (Object) this;
        NuclearWorkshop.paid(machine);
        NuclearWorkshop.completed(machine, "field/scrub", 16, "scrubbing", 20);
    }

    @Inject(method = "restoreSupplies", at = @At("RETURN"))
    private void auram$cancel(CallbackInfoReturnable<Boolean> callback) {
        if (callback.getReturnValue()) NuclearWorkshop.invalidate((RadiationScrubber) (Object) this);
    }
}
