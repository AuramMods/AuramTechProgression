package art.arcane.auramtechprogression.mixin.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerProgress;
import blusunrize.immersiveengineering.api.multiblocks.blocks.env.IMultiblockLevel;
import blusunrize.immersiveengineering.common.blocks.multiblocks.process.MultiblockProcess;
import blusunrize.immersiveengineering.common.blocks.multiblocks.process.ProcessContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MultiblockProcess.class, remap = false)
abstract class ProcessorWorkMixin {
    @Inject(method = "processFinish", at = @At("RETURN"))
    private void auram$recordCompletedProcess(ProcessContext<?> context, IMultiblockLevel level, CallbackInfo ci) {
        var machine = EngineerProgress.master(level);
        var owner = EngineerProgress.owner(machine);
        if (owner == null) return;
        var process = (MultiblockProcess<?, ?>) (Object) this;
        String name = EngineerProgress.machineName(machine);
        EngineerProgress.work(owner, "work/" + name, 13, "production", 1, 24);
        var recipe = process.getRecipeId();
        EngineerProgress.work(owner, "recipe/" + name + "/" + recipe, 5, "production", 0, 0);
        if (name.equals("arc_furnace") && EngineerProgress.MOD.equals(recipe.getNamespace())
                && recipe.getPath().startsWith("recycling/")) {
            EngineerProgress.work(owner, "work/arc_recycling", 15, "production", 0, 0);
        }
    }
}
