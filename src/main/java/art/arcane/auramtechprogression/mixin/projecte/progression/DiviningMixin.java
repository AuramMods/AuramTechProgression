package art.arcane.auramtechprogression.mixin.projecte.progression;

import art.arcane.auramtechprogression.compat.projecte.EquivalenceAdaptations;
import art.arcane.auramtechprogression.compat.projecte.EquivalenceProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import moze_intel.projecte.gameObjs.items.DiviningRod;
import moze_intel.projecte.utils.WorldHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.stream.StreamSupport;

@Mixin(DiviningRod.class)
abstract class DiviningMixin {
    @WrapMethod(method = "useOn")
    private InteractionResult auram$survey(UseOnContext use, Operation<InteractionResult> original) {
        var result = original.call(use);
        if (result == InteractionResult.CONSUME && use.getPlayer() instanceof ServerPlayer player)
            EquivalenceProgress.work(player, "survey/scan", 8, "survey", 1, 8);
        return result;
    }

    @WrapOperation(method = "useOn", at = @At(value = "INVOKE", remap = false, target =
            "Lmoze_intel/projecte/utils/WorldHelper;getPositionsFromBox(Lnet/minecraft/world/phys/AABB;)Ljava/lang/Iterable;"))
    private Iterable<BlockPos> auram$loadedExtension(AABB stock, Operation<Iterable<BlockPos>> original, UseOnContext use) {
        var base = original.call(stock);
        int bonus = EquivalenceAdaptations.benefit(use.getPlayer(), EquivalenceAdaptations.Perk.DIVINING);
        var axis = use.getClickedFace().getAxis();
        double depth = axis.choose(stock.getXsize(), stock.getYsize(), stock.getZsize());
        if (bonus <= 0 || depth < 1) return base;
        var extended = WorldHelper.getDeepBox(use.getClickedPos(), use.getClickedFace(), (int) depth + bonus);
        var level = use.getLevel();
        return () -> StreamSupport.stream(WorldHelper.getPositionsFromBox(extended).spliterator(), false)
                .filter(pos -> stock.minX <= pos.getX() && pos.getX() <= stock.maxX
                        && stock.minY <= pos.getY() && pos.getY() <= stock.maxY
                        && stock.minZ <= pos.getZ() && pos.getZ() <= stock.maxZ
                        || !level.isOutsideBuildHeight(pos) && level.hasChunkAt(pos))
                .map(BlockPos::immutable)
                .iterator();
    }
}
