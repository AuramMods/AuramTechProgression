package art.arcane.auramtechprogression.mixin.nuclear;

import art.arcane.auramtechprogression.compat.nuclear.NuclearAdaptations;
import art.arcane.auramtechprogression.compat.nuclear.NuclearProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import nc.radiation.MedicineItem;
import nc.radiation.PlayerRadiation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = PlayerRadiation.class, remap = false)
abstract class PlayerRadiationMixin {
    @WrapMethod(method = "report")
    private static void auram$survey(ServerPlayer player, Operation<Void> original) {
        original.call(player);
        NuclearProgress.work(player, "field/survey", 10, "survey", 1, 8);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnc/radiation/RadiationShielding;equippedResistance(Lnet/minecraft/world/entity/LivingEntity;)D"))
    private static double auram$shield(LivingEntity wearer, Operation<Double> original) {
        double resistance = original.call(wearer);
        if (resistance <= 0 || !(wearer instanceof ServerPlayer player)) return resistance;
        if (NuclearProgress.has(player, "field/survey")
                && !NuclearProgress.has(player, "field/shield")) {
            NuclearProgress.work(player, "field/shield", 12, "survey", 0, 0);
        }
        int percent = NuclearAdaptations.benefit(player, NuclearAdaptations.Perk.SHIELD);
        return percent > 0 ? resistance * (percent / 100.0) : resistance;
    }

    @WrapMethod(method = "treat")
    private static void auram$treated(ServerPlayer player, MedicineItem.Kind medicine, Operation<Void> original) {
        double dose = PlayerRadiation.dose(player);
        original.call(player, medicine);
        if (dose > 0 && medicine != MedicineItem.Kind.RAD_X) {
            NuclearProgress.work(player, "field/treat", 12, "treatment", 1, 10);
        }
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnc/radiation/PlayerRadiation;drain(Lnet/minecraft/nbt/CompoundTag;Ljava/lang/String;Ljava/lang/String;D)D"))
    private static double auram$drain(CompoundTag data, String key, String recentKey, double rate, Operation<Double> original,
                                      @Local(argsOnly = true) ServerPlayer player) {
        int percent = rate > 0 ? NuclearAdaptations.benefit(player, NuclearAdaptations.Perk.MEDICINE) : 0;
        return original.call(data, key, recentKey, percent > 0 ? rate * (percent / 100.0) : rate);
    }
}
