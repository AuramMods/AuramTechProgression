package art.arcane.auramtechprogression.mixin.tconstruct.progression;

import art.arcane.auramtechprogression.compat.forging.ForgingAdaptations;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import slimeknights.tconstruct.library.tools.helper.ToolDamageUtil;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

@Mixin(value = ToolDamageUtil.class, remap = false)
abstract class WearMixin {
    @WrapOperation(method = "damage", at = @At(value = "INVOKE",
            target = "Lslimeknights/tconstruct/library/tools/helper/ToolDamageUtil;directDamage(Lslimeknights/tconstruct/library/tools/nbt/IToolStackView;ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)Z"))
    private static boolean auram$heatTreat(IToolStackView tool, int amount, LivingEntity actor, ItemStack stack,
                                           Operation<Boolean> original) {
        return original.call(tool, ForgingAdaptations.wear(actor, amount), actor, stack);
    }
}
