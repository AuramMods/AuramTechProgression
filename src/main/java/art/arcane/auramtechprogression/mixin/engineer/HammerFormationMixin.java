package art.arcane.auramtechprogression.mixin.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerProgress;
import blusunrize.immersiveengineering.api.multiblocks.MultiblockHandler.IMultiblock;
import blusunrize.immersiveengineering.common.items.HammerItem;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = HammerItem.class, remap = false)
abstract class HammerFormationMixin {
    @WrapOperation(method = "onItemUseFirst", at = @At(value = "INVOKE",
            target = "Lblusunrize/immersiveengineering/api/multiblocks/MultiblockHandler$IMultiblock;createStructure(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/world/entity/player/Player;)Z"))
    private boolean auram$recordFormation(IMultiblock template, Level level, BlockPos pos, Direction side, Player player,
                                          Operation<Boolean> vanilla) {
        boolean formed = vanilla.call(template, level, pos, side, player);
        if (formed && !level.isClientSide && EngineerProgress.MOD.equals(template.getUniqueName().getNamespace())) {
            var master = EngineerProgress.master(level.getBlockEntity(pos));
            if (master != null) {
                EngineerProgress.establishOwner(master, player);
                EngineerProgress.work(player, "form/" + EngineerProgress.machineName(master), 14, "formation", 0, 0);
            }
        }
        return formed;
    }
}
