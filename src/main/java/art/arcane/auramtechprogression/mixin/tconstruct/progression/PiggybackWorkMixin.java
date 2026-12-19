package art.arcane.auramtechprogression.mixin.tconstruct.progression;

import art.arcane.auramtechprogression.compat.forging.ForgingProgress;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import slimeknights.tconstruct.gadgets.item.PiggyBackPackItem;

@Mixin(value = PiggyBackPackItem.class, remap = false)
abstract class PiggybackWorkMixin {
    @Inject(method = "interactLivingEntity", at = @At("RETURN"), remap = true)
    private void auram$finishedPickup(ItemStack stack, Player actor, LivingEntity target, InteractionHand hand,
                                      CallbackInfoReturnable<InteractionResult> result) {
        if (result.getReturnValue() == InteractionResult.SUCCESS && actor instanceof ServerPlayer player && target instanceof Pig) {
            ForgingProgress.carried(player);
        }
    }
}
