package art.arcane.auramtechprogression.mixin.enderio.progression;

import art.arcane.auramtechprogression.compat.enderio.EnderProgress;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.enderio.enderio.content.tools.vials.SoulVialItem", remap = false)
abstract class SoulVialMixin {
    @Inject(method = {"interactLivingEntity", "m_6880_"}, at = @At("RETURN"))
    private void auram$capture(ItemStack stack, Player player, LivingEntity target, InteractionHand hand,
                               CallbackInfoReturnable<InteractionResult> cir) {
        if (cir.getReturnValue().consumesAction()) {
            EnderProgress.captured(player, BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()));
        }
    }
}
