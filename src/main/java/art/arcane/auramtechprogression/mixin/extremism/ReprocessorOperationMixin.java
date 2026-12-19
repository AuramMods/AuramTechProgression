package art.arcane.auramtechprogression.mixin.extremism;

import art.arcane.auramtechprogression.compat.extremereactors.ExtremismAdaptations;
import art.arcane.auramtechprogression.compat.extremereactors.ExtremismProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import it.zerono.mods.extremereactors.gamecontent.multiblock.reprocessor.MultiblockReprocessor;
import it.zerono.mods.zerocore.lib.data.IoDirection;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(value = MultiblockReprocessor.class, remap = false)
public abstract class ReprocessorOperationMixin {
    @ModifyConstant(method = {"canProcess", "lambda$new$2"}, constant = @Constant(doubleValue = 25.0), require = 2)
    private double auram$recipeCost(double base) {
        return base - ExtremismAdaptations.benefit(ExtremismProgress.operator(this), ExtremismAdaptations.Perk.RECOVERY);
    }

    @WrapMethod(method = "updateServer")
    private boolean auram$observeResult(Operation<Boolean> original) {
        var player = ExtremismProgress.operator(this);
        if (player == null) return original.call();
        var machine = (MultiblockReprocessor) (Object) this;
        var output = machine.getItemHandler(IoDirection.Output);
        int before = output.getStackInSlot(0).getCount();
        boolean changed = original.call();
        var result = output.getStackInSlot(0);
        if (result.getCount() > before) {
            var key = BuiltInRegistries.ITEM.getKey(result.getItem());
            ExtremismProgress.machineWork(player, "reprocessor/" + key.getPath(), 20, "reprocessing", 2, 20);
        }
        return changed;
    }
}
