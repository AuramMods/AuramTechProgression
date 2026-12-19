package art.arcane.auramtechprogression.mixin.psionic;

import art.arcane.auramtechprogression.compat.psionic.PsionicSpells;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vazkii.psi.api.spell.SpellContext;
import vazkii.psi.common.spell.trick.block.PieceTrickBreakBlock;

@Mixin(value = PieceTrickBreakBlock.class, remap = false)
abstract class BlockWorkMixin {
    @WrapOperation(method = "removeBlockWithDrops", at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayerGameMode;destroyBlock(Lnet/minecraft/core/BlockPos;)Z"),
            @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayerGameMode;m_9280_(Lnet/minecraft/core/BlockPos;)Z")
    }, require = 1)
    private static boolean auram$brokenBySpell(ServerPlayerGameMode mode, BlockPos pos, Operation<Boolean> original,
                                              SpellContext context) {
        boolean broken = original.call(mode, pos);
        if (broken) PsionicSpells.completed(context, "exercise/block_work", 14, true);
        return broken;
    }
}
