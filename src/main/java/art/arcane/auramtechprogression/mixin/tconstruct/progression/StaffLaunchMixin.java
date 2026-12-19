package art.arcane.auramtechprogression.mixin.tconstruct.progression;

import art.arcane.auramtechprogression.compat.forging.ForgingProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;
import slimeknights.tconstruct.tools.modifiers.ability.sling.BonkingModifier;
import slimeknights.tconstruct.tools.modifiers.ability.sling.FlingingModifier;
import slimeknights.tconstruct.tools.modifiers.ability.sling.SpringingModifier;
import slimeknights.tconstruct.tools.modifiers.ability.sling.WarpingModifier;

@Mixin(value = {BonkingModifier.class, FlingingModifier.class, SpringingModifier.class, WarpingModifier.class}, remap = false)
abstract class StaffLaunchMixin {
    @WrapOperation(method = "beforeReleaseUsing", at = @At(value = "INVOKE",
            target = "Lslimeknights/tconstruct/library/modifiers/hook/special/sling/SlingLaunchModifierHook;afterSlingLaunch(Lslimeknights/tconstruct/library/tools/nbt/IToolStackView;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;Lslimeknights/tconstruct/library/modifiers/ModifierEntry;FFLnet/minecraft/world/phys/Vec3;)V"))
    private void auram$successfulLaunch(IToolStackView tool, LivingEntity holder, LivingEntity target,
                                        ModifierEntry modifier, float force, float multiplier, Vec3 angle,
                                        Operation<Void> original) {
        original.call(tool, holder, target, modifier, force, multiplier, angle);
        ForgingProgress.staffWorked(holder, tool);
    }
}
