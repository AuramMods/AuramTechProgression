package art.arcane.auramtechprogression.mixin.integrator;

import art.arcane.auramtechprogression.compat.integrator.FootSwitch;
import art.arcane.auramtechprogression.compat.integrator.IntegratorMachines;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.cyclops.integrateddynamics.block.BlockSqueezer;
import org.cyclops.integrateddynamics.blockentity.BlockEntitySqueezer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BlockSqueezer.class, remap = false)
abstract class ManualPressMixin {
    @WrapOperation(method = {"updateEntityAfterFallOn", "m_5548_"}, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean auram$landing(Level level, BlockPos pos, BlockState next, Operation<Boolean> original,
                                  @Local(argsOnly = true) Entity actor) {
        boolean result = original.call(level, pos, next);
        if (actor instanceof Player player && level.getBlockEntity(pos) instanceof BlockEntitySqueezer press) {
            if (result) IntegratorMachines.landed(player, press);
            FootSwitch.landed(player, press);
        }
        return result;
    }

    @ModifyReturnValue(method = {"getAnalogOutputSignal", "m_6782_"}, at = @At("RETURN"))
    private int auram$signal(int original, BlockState state, Level level, BlockPos pos) {
        return FootSwitch.signal(level, pos, original);
    }
}
