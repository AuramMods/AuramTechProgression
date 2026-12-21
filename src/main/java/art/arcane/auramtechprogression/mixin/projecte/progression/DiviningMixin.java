package art.arcane.auramtechprogression.mixin.projecte.progression;

import art.arcane.auramtechprogression.compat.projecte.DivinersCut;
import com.llamalad7.mixinextras.sugar.Local;
import art.arcane.auramtechprogression.compat.projecte.EquivalenceProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import moze_intel.projecte.gameObjs.items.DiviningRod;
import net.minecraft.world.item.ItemStack;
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
        if (result == InteractionResult.CONSUME && use.getPlayer() instanceof ServerPlayer player) {
            EquivalenceProgress.work(player, "survey/scan", 8, "survey", 1, 8);
            DivinersCut.finish(player, use);
        }
        return result;
    }

    @WrapOperation(method = "useOn", at = @At(value = "INVOKE", remap = false, target =
            "Lmoze_intel/projecte/utils/WorldHelper;getPositionsFromBox(Lnet/minecraft/world/phys/AABB;)Ljava/lang/Iterable;"))
    private Iterable<BlockPos> auram$loadedSweep(AABB stock, Operation<Iterable<BlockPos>> original, UseOnContext use) {
        var base = original.call(stock);
        if (!(use.getPlayer() instanceof ServerPlayer player) || !DivinersCut.begin(player, use)) return base;
        return () -> StreamSupport.stream(base.spliterator(), false).filter(pos -> DivinersCut.visible(player, pos)).iterator();
    }

    @WrapOperation(method = "useOn", at = @At(value = "INVOKE", remap = false, target =
            "Lmoze_intel/projecte/utils/EMCHelper;getEmcValue(Lnet/minecraft/world/item/ItemStack;)J"))
    private long auram$bearing(ItemStack stack, Operation<Long> original, UseOnContext use, @Local BlockPos pos) {
        long value = original.call(stack);
        if (use.getPlayer() instanceof ServerPlayer player) DivinersCut.read(player, pos, value);
        return value;
    }
}
