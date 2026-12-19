package art.arcane.auramtechprogression.mixin.tconstruct.progression;

import art.arcane.auramtechprogression.compat.forging.ForgingProgress;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import slimeknights.tconstruct.library.tools.context.ToolHarvestContext;
import slimeknights.tconstruct.library.tools.helper.ToolHarvestLogic;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

@Mixin(value = ToolHarvestLogic.class, remap = false)
abstract class ToolHarvestMixin {
    @Inject(method = "breakBlock(Lslimeknights/tconstruct/library/tools/nbt/IToolStackView;Lnet/minecraft/world/item/ItemStack;Lslimeknights/tconstruct/library/tools/context/ToolHarvestContext;Z)Z",
            at = @At(value = "INVOKE", remap = true, shift = At.Shift.AFTER,
                    target = "Lnet/minecraft/world/level/block/Block;playerDestroy(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/item/ItemStack;)V"))
    private static void auram$harvest(IToolStackView tool, ItemStack stack, ToolHarvestContext context,
                                      boolean useLastXP, CallbackInfoReturnable<Boolean> ci) {
        if (!tool.isBroken() && context.isEffective()) ForgingProgress.harvest(context.getPlayer(), stack);
    }
}
