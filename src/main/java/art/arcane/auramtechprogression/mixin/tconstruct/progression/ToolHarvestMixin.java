package art.arcane.auramtechprogression.mixin.tconstruct.progression;

import art.arcane.auramtechprogression.compat.forging.MoltenEdge;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import slimeknights.tconstruct.library.tools.context.ToolHarvestContext;
import slimeknights.tconstruct.library.tools.helper.ToolHarvestLogic;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

@Mixin(value = ToolHarvestLogic.class, remap = false)
abstract class ToolHarvestMixin {
    @WrapOperation(method = "breakBlock(Lslimeknights/tconstruct/library/tools/nbt/IToolStackView;Lnet/minecraft/world/item/ItemStack;Lslimeknights/tconstruct/library/tools/context/ToolHarvestContext;Z)Z",
            at = @At(value = "INVOKE", remap = true,
                    target = "Lnet/minecraft/world/level/block/Block;playerDestroy(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/item/ItemStack;)V"))
    private static void auram$harvest(Block block, Level level, Player player, BlockPos pos, BlockState state, BlockEntity tile,
                                      ItemStack stack, Operation<Void> original, @Local(argsOnly = true) IToolStackView tool,
                                      @Local(argsOnly = true) ToolHarvestContext context) {
        MoltenEdge.harvest(context, stack, !tool.isBroken(), () -> original.call(block, level, player, pos, state, tile, stack));
    }
}
