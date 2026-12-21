package art.arcane.auramtechprogression.mixin.nuclear;

import art.arcane.auramtechprogression.compat.nuclear.FieldMedic;
import art.arcane.auramtechprogression.compat.nuclear.NuclearProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import nc.radiation.MedicineItem;
import nc.radiation.PlayerRadiation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = PlayerRadiation.class, remap = false)
abstract class PlayerRadiationMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnc/radiation/RadiationShielding;equippedResistance(Lnet/minecraft/world/entity/LivingEntity;)D"))
    private static double auram$shield(LivingEntity wearer, Operation<Double> original) {
        double resistance = original.call(wearer);
        if (resistance <= 0 || !(wearer instanceof ServerPlayer player)) return resistance;
        if (NuclearProgress.has(player, "field/survey")
                && !NuclearProgress.has(player, "field/shield")) {
            NuclearProgress.work(player, "field/shield", 12, "survey", 0, 0);
        }
        return resistance;
    }

    @WrapMethod(method = "treat")
    private static void auram$treated(ServerPlayer player, MedicineItem.Kind medicine, Operation<Void> original) {
        double dose = PlayerRadiation.dose(player);
        original.call(player, medicine);
        if (dose > 0 && medicine != MedicineItem.Kind.RAD_X && !FieldMedic.assisted(player)) {
            NuclearProgress.work(player, "field/treat", 12, "treatment", 1, 10);
        }
    }

}
