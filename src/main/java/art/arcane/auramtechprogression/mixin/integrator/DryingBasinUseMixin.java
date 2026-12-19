package art.arcane.auramtechprogression.mixin.integrator;

import art.arcane.auramtechprogression.compat.integrator.IntegratorMachines;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.cyclops.integrateddynamics.block.BlockDryingBasin;
import org.cyclops.integrateddynamics.block.BlockMechanicalDryingBasin;
import org.cyclops.integrateddynamics.blockentity.BlockEntityDryingBasin;
import org.cyclops.integrateddynamics.blockentity.BlockEntityMechanicalDryingBasin;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = {BlockDryingBasin.class, BlockMechanicalDryingBasin.class}, remap = false)
abstract class DryingBasinUseMixin {
    @WrapMethod(method = {"use", "m_6227_"})
    private InteractionResult auram$interact(BlockState state, Level level, BlockPos pos, Player player,
                                             InteractionHand hand, BlockHitResult hit, Operation<InteractionResult> original) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof BlockEntityDryingBasin basin) {
            var input = basin.getTank().getFluidAmount();
            var output = basin.getInventory().getItem(0);
            var result = original.call(state, level, pos, player, hand, hit);
            if (result.consumesAction()) {
                IntegratorMachines.poured(player, basin, input);
                IntegratorMachines.collected(player, basin, output);
            }
            return result;
        }
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof BlockEntityMechanicalDryingBasin basin) {
            var input = basin.getTankInput().getFluidAmount();
            var result = original.call(state, level, pos, player, hand, hit);
            if (result.consumesAction()) IntegratorMachines.poured(player, basin, input);
            return result;
        }
        return original.call(state, level, pos, player, hand, hit);
    }
}
