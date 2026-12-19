package art.arcane.auramtechprogression.mixin.pneumatics;

import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsAdaptations;
import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsEquipment;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.desht.pneumaticcraft.api.pneumatic_armor.ICommonArmorHandler;
import me.desht.pneumaticcraft.common.pneumatic_armor.handlers.JetBootsHandler;
import net.minecraft.world.entity.EquipmentSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = JetBootsHandler.class, remap = false)
abstract class JetBootsCostMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lme/desht/pneumaticcraft/api/pneumatic_armor/ICommonArmorHandler;addAir(Lnet/minecraft/world/entity/EquipmentSlot;I)F"))
    private float auram$paidLift(ICommonArmorHandler armor, EquipmentSlot slot, int change, Operation<Float> original) {
        return original.call(armor, slot, PneumaticsEquipment.drain(armor.getPlayer(), PneumaticsAdaptations.Perk.BOOTS, change));
    }
}
