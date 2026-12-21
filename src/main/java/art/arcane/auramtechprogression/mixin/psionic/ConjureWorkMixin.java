package art.arcane.auramtechprogression.mixin.psionic;

import art.arcane.auramtechprogression.compat.psionic.MovingGeometry;
import art.arcane.auramtechprogression.compat.psionic.PsionicSpells;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vazkii.psi.api.spell.SpellContext;
import vazkii.psi.common.block.BlockConjured;
import vazkii.psi.common.spell.trick.block.PieceTrickConjureBlock;

@Mixin(value = PieceTrickConjureBlock.class, remap = false)
abstract class ConjureWorkMixin {
    private static final String CAST = "conjure(Lvazkii/psi/api/spell/SpellContext;Ljava/lang/Number;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/state/BlockState;)V";

    @WrapOperation(method = CAST, at = @At(value = "INVOKE",
            target = "Lvazkii/psi/common/spell/trick/block/PieceTrickConjureBlock;conjure(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/block/state/BlockState;)Z"),
            require = 1)
    private static boolean auram$conjured(Level level, BlockPos pos, Player player, BlockState state, Operation<Boolean> original,
                                         SpellContext context, Number time) {
        boolean placed = original.call(level, pos, player, state);
        if (placed) {
            MovingGeometry.remember(context, pos, state, time);
            PsionicSpells.completed(context, state.getValue(BlockConjured.LIGHT) ? "construct/light" : "construct/block", 14, true);
            if (time != null && time.intValue() > 0) PsionicSpells.completed(context, "construct/timed", 10, true);
        }
        return placed;
    }

}
