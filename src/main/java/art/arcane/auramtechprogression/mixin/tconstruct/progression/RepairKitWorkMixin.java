package art.arcane.auramtechprogression.mixin.tconstruct.progression;

import art.arcane.auramtechprogression.compat.forging.ForgingAdaptations;
import art.arcane.auramtechprogression.compat.forging.ForgingProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import slimeknights.tconstruct.library.tools.helper.ToolDamageUtil;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;
import slimeknights.tconstruct.tools.item.RepairKitItem;

@Mixin(value = RepairKitItem.class, remap = false)
abstract class RepairKitWorkMixin {
    @WrapOperation(method = "overrideStackedOnOther", remap = true, at = @At(value = "INVOKE", remap = false,
            target = "Lslimeknights/tconstruct/library/tools/helper/ToolDamageUtil;repair(Lslimeknights/tconstruct/library/tools/nbt/IToolStackView;I)V"))
    private void auram$repairKit(IToolStackView tool, int nativeRepair, Operation<Void> original,
                                 @Local(argsOnly = true) Player actor) {
        int previous = tool.getDamage();
        original.call(tool, ForgingAdaptations.kitRepair(actor, nativeRepair));
        if (actor instanceof ServerPlayer player && tool.getDamage() < previous) ForgingProgress.repair(player);
    }
}
