package art.arcane.auramtechprogression.mixin.thermodynamics;

import art.arcane.auramtechprogression.compat.thermal.ThermodynamicsProgress;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "cofh.lib.common.block.CropBlockCoFH", remap = false)
abstract class CropHarvestMixin {
    @Inject(method = "harvest", at = @At("RETURN"))
    private void auram$harvest(Level level, BlockPos pos, BlockState before, Player player,
                               boolean replant, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ() && level instanceof ServerLevel && level.getBlockState(pos) != before)
            ThermodynamicsProgress.harvested(player, before);
    }
}
