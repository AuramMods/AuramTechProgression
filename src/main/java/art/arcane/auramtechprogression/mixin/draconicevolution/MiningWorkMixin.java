package art.arcane.auramtechprogression.mixin.draconicevolution;

import art.arcane.auramtechprogression.compat.draconicevolution.DraconicProgress;
import com.brandon3055.brandonscore.inventory.BlockToStackHelper;
import com.brandon3055.brandonscore.inventory.InventoryDynamic;
import com.brandon3055.draconicevolution.items.equipment.IModularMiningTool;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = BlockToStackHelper.class, remap = false)
abstract class MiningWorkMixin {
    @WrapMethod(method = "breakAndCollectWithPlayer(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lcom/brandon3055/brandonscore/inventory/InventoryDynamic;Lnet/minecraft/world/entity/player/Player;I)V")
    private static void auram$removedBlock(Level level, BlockPos pos, InventoryDynamic inventory, Player actor,
                                           int xp, Operation<Void> original) {
        if (!(actor instanceof ServerPlayer player) || !(player.getMainHandItem().getItem() instanceof IModularMiningTool)) {
            original.call(level, pos, inventory, actor, xp);
            return;
        }
        BlockState originalState = level.getBlockState(pos);
        original.call(level, pos, inventory, actor, xp);
        if (!originalState.isAir() && !level.getBlockState(pos).is(originalState.getBlock())) {
            DraconicProgress.repeat(player, "tool/aoe", 14, 1, 60);
        }
    }
}
