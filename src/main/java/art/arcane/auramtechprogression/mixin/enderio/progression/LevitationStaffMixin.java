package art.arcane.auramtechprogression.mixin.enderio.progression;

import art.arcane.auramtechprogression.compat.enderio.EnderProgress;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.enderio.enderio.content.tools.LevitationStaffItem", remap = false)
abstract class LevitationStaffMixin {
    @Inject(method = "onTickWhenActive", at = @At("TAIL"))
    private void auram$paidLift(Player player, ItemStack stack, Level level, Entity entity, int slot, boolean selected,
                               CallbackInfo ci) {
        if (!level.isClientSide) EnderProgress.levitated(player);
    }
}
