package art.arcane.auramtechprogression.mixin.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerProgress;
import blusunrize.immersiveengineering.api.multiblocks.blocks.env.IMultiblockBEHelper;
import blusunrize.immersiveengineering.api.multiblocks.blocks.registry.MultiblockPartBlock;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = MultiblockPartBlock.class, remap = false)
abstract class MultiblockUseMixin {
    @WrapOperation(method = {"use", "m_6227_"}, at = @At(value = "INVOKE",
            target = "Lblusunrize/immersiveengineering/api/multiblocks/blocks/env/IMultiblockBEHelper;click(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult auram$adoptExisting(IMultiblockBEHelper<?> helper, Player player, InteractionHand hand,
                                                    BlockHitResult hit, Operation<InteractionResult> vanilla) {
        var result = vanilla.call(helper, player, hand, hit);
        if (!player.level().isClientSide && result.consumesAction()) {
            var context = helper.getContext();
            if (context != null) EngineerProgress.establishOwner(EngineerProgress.master(context.getLevel()), player);
        }
        return result;
    }
}
