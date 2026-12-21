package art.arcane.auramtechprogression.mixin.pneumatics;

import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.desht.pneumaticcraft.api.pneumatic_armor.ICommonArmorHandler;
import me.desht.pneumaticcraft.common.pneumatic_armor.handlers.JetBootsHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = JetBootsHandler.class, remap = false)
abstract class JetBootsCostMixin {
    @WrapMethod(method = "tick")
    private void auram$keepPendingImpulse(ICommonArmorHandler armor, boolean enabled, Operation<Void> original) {
        if (enabled && armor.getPlayer() instanceof ServerPlayer pilot && pilot.hurtMarked && pilot.hasImpulse) {
            var impulse = pilot.getDeltaMovement();
            original.call(armor, true);
            pilot.setDeltaMovement(impulse);
        } else {
            original.call(armor, enabled);
        }
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lme/desht/pneumaticcraft/api/pneumatic_armor/ICommonArmorHandler;addAir(Lnet/minecraft/world/entity/EquipmentSlot;I)F"))
    private float auram$paidLift(ICommonArmorHandler armor, EquipmentSlot slot, int change, Operation<Float> original) {
        int before = armor.getAir(slot);
        float result = original.call(armor, slot, change);
        if (slot == EquipmentSlot.FEET && change < 0 && before >= -change && armor.getAir(slot) < before
                && armor.getPlayer() instanceof ServerPlayer player && !player.onGround() && !PneumaticsProgress.has(player, "armor/paid_lift")) {
            PneumaticsProgress.work(player, "armor/paid_lift", 13, "fieldwork", 0, 0);
        }
        return result;
    }
}
