package art.arcane.auramtechprogression.mixin.mekanism.progression;

import art.arcane.auramtechprogression.compat.mekanism.MekanistProgress;
import mekanism.common.item.ItemConfigurator;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.interfaces.ISideConfiguration;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ItemConfigurator.class, remap = false)
abstract class ConfiguratorWorkMixin {
    @Inject(method = "useOn", at = @At("RETURN"), remap = true)
    private void auram$readSide(UseOnContext context, CallbackInfoReturnable<InteractionResult> result) {
        if (result.getReturnValue() != InteractionResult.SUCCESS || !(context.getPlayer() instanceof ServerPlayer player)
                || player.isShiftKeyDown()) return;
        var stack = context.getItemInHand();
        var mode = ((ItemConfigurator) (Object) this).getMode(stack);
        if (mode.isConfigurating() && context.getLevel().getBlockEntity(context.getClickedPos()) instanceof TileEntityMekanism tile
                && tile instanceof ISideConfiguration configuration && configuration.getConfig().supports(mode.getTransmission())
                && configuration.getConfig().getConfig(mode.getTransmission()) != null) {
            MekanistProgress.inspected(player, tile);
        }
    }
}
