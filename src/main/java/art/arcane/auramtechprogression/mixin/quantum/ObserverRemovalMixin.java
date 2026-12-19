package art.arcane.auramtechprogression.mixin.quantum;

import art.arcane.auramtechprogression.compat.quantum.QuantumProgress;
import com.acikek.qcraft.block.AutomatedObserver;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DiodeBlock.class)
abstract class ObserverRemovalMixin {
    @Inject(method = "onRemove", at = @At("TAIL"))
    private void auram$forgetRemovedObserver(BlockState previous, Level level, BlockPos pos, BlockState next,
                                               boolean moving, CallbackInfo ci) {
        if (level instanceof ServerLevel server && previous.getBlock() instanceof AutomatedObserver
                && !next.is(previous.getBlock())) QuantumProgress.forgetObserver(server, pos);
    }
}
