package art.arcane.auramtechprogression.mixin.integrator;

import art.arcane.auramtechprogression.compat.integrator.IntegratorMachines;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.cyclops.integrateddynamics.blockentity.BlockEntityDryingBasin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BlockEntityDryingBasin.TickerServer.class, remap = false)
abstract class ManualBasinTickerMixin {
    @ModifyExpressionValue(method = "update(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lorg/cyclops/integrateddynamics/blockentity/BlockEntityDryingBasin;)V",
            at = @At(value = "INVOKE", target = "Lorg/cyclops/integrateddynamics/core/recipe/type/RecipeDryingBasin;getDuration()I"))
    private int auram$duration(int duration, @Local(argsOnly = true) BlockEntityDryingBasin basin) {
        return IntegratorMachines.manualDuration(basin, duration);
    }

    @WrapMethod(method = "update(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lorg/cyclops/integrateddynamics/blockentity/BlockEntityDryingBasin;)V")
    private void auram$cast(Level level, BlockPos pos, BlockState state, BlockEntityDryingBasin basin, Operation<Void> original) {
        var player = IntegratorMachines.manualBasinContributor(basin);
        int progress = basin.getProgress();
        int fluid = basin.getTank().getFluidAmount();
        var output = basin.getInventory().getItem(0);
        original.call(level, pos, state, basin);
        if (progress > 0 && basin.getProgress() == 0 && !basin.isRemoved()
                && (basin.getTank().getFluidAmount() < fluid || (output != basin.getInventory().getItem(0)
                && !basin.getInventory().getItem(0).isEmpty()))) {
            IntegratorMachines.manualCasted(basin, player);
        }
    }
}
