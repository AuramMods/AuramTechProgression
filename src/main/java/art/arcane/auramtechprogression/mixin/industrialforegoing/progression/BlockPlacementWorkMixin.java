package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.block.resourceproduction.tile.BlockPlacerTile;
import com.buuz135.industrial.utils.IFFakePlayer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BlockPlacerTile.class, remap = false)
abstract class BlockPlacementWorkMixin {
    @WrapOperation(method = "work", at = @At(value = "INVOKE",
            target = "Lcom/buuz135/industrial/utils/IFFakePlayer;placeBlock(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean auram$placedBlock(IFFakePlayer worker, Level level, BlockPos pos, ItemStack stack,
                                      Operation<Boolean> original) {
        boolean placed = original.call(worker, level, pos, stack);
        // Native placement starts with an empty target. Forge can return CONSUME after placing on the server.
        if (!level.isEmptyBlock(pos)) {
            IndustrialistProgress.work((BlockPlacerTile) (Object) this, "work/place", 14, 2, 32);
        }
        return placed;
    }
}
