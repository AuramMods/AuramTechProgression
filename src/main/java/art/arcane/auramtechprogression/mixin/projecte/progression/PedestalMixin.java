package art.arcane.auramtechprogression.mixin.projecte.progression;

import art.arcane.auramtechprogression.compat.projecte.EquivalenceProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import moze_intel.projecte.gameObjs.block_entities.DMPedestalBlockEntity;
import moze_intel.projecte.gameObjs.blocks.Pedestal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Pedestal.class)
abstract class PedestalMixin {
    @WrapMethod(method = "use")
    private InteractionResult auram$activePedestal(BlockState state, Level level, BlockPos pos, Player actor, InteractionHand hand,
                                                 BlockHitResult hit, Operation<InteractionResult> original) {
        if (!(actor instanceof ServerPlayer player) || !EquivalenceProgress.eligible(player)
                || !(level.getBlockEntity(pos) instanceof DMPedestalBlockEntity pedestal))
            return original.call(state, level, pos, actor, hand, hit);
        boolean wasActive = pedestal.getActive();
        var result = original.call(state, level, pos, actor, hand, hit);
        if (!wasActive && pedestal.getActive()) {
            var key = BuiltInRegistries.ITEM.getKey(pedestal.getInventory().getStackInSlot(0).getItem());
            EquivalenceProgress.work(player, "pedestal/active", 10, "pedestal", 0, 0);
            if ("projecte".equals(key.getNamespace()))
                EquivalenceProgress.work(player, "pedestal/" + key.getPath(), 5, "pedestal_artifact", 0, 0);
        }
        return result;
    }
}
