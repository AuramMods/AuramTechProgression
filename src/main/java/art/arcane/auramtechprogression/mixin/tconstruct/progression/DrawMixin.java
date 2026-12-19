package art.arcane.auramtechprogression.mixin.tconstruct.progression;

import art.arcane.auramtechprogression.compat.forging.ForgingAdaptations;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import slimeknights.tconstruct.library.tools.helper.ModifierUtil;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

@Mixin(value = ModifierUtil.class, remap = false)
abstract class DrawMixin {
    @ModifyReturnValue(method = "getInaccuracy", at = @At("RETURN"))
    private static float auram$trueDraw(float spread, IToolStackView tool, LivingEntity actor) {
        return ForgingAdaptations.spread(actor, spread);
    }
}
