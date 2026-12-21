package art.arcane.auramtechprogression.mixin.integrator;

import art.arcane.auramtechprogression.compat.integrator.IntegratorMachines;
import art.arcane.auramtechprogression.compat.integrator.FootSwitch;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.cyclops.integrateddynamics.blockentity.BlockEntitySqueezer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = BlockEntitySqueezer.Ticker.class, remap = false)
abstract class ManualPressTickerMixin {
    @WrapMethod(method = "update(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lorg/cyclops/integrateddynamics/blockentity/BlockEntitySqueezer;)V")
    private void auram$press(Level level, BlockPos pos, BlockState state, BlockEntitySqueezer press, Operation<Void> original) {
        var player = IntegratorMachines.pressContributor(press);
        original.call(level, pos, state, press);
        FootSwitch.tick(press);
        if (player != null && press.getInventory().getItem(0).isEmpty()) {
            IntegratorMachines.manualPressed(press, player);
        }
    }
}
