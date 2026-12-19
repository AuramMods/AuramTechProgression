package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.ElectricianProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import mrtjp.projectred.api.IScrewdriver;
import mrtjp.projectred.core.block.ProjectRedBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ProjectRedBlock.class)
abstract class OrientableBlockMixin {
    @WrapMethod(method = "use")
    private InteractionResult auram$recordAdjustment(BlockState state, Level level, BlockPos pos, Player actor,
                                                      InteractionHand hand, BlockHitResult hit, Operation<InteractionResult> original) {
        boolean screwdriver = actor.getItemInHand(hand).getItem() instanceof IScrewdriver;
        var result = original.call(state, level, pos, actor, hand, hit);
        if (screwdriver && actor instanceof ServerPlayer player && result.consumesAction()
                && !state.equals(level.getBlockState(pos))) {
            ElectricianProgress.work(player, "tool/adjusted", 10, "adjustment", 1, 12);
        }
        return result;
    }
}
