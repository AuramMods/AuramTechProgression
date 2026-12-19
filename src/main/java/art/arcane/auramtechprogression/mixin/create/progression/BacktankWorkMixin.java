package art.arcane.auramtechprogression.mixin.create.progression;

import art.arcane.auramtechprogression.compat.create.progression.CreationistAdaptations;
import art.arcane.auramtechprogression.compat.create.progression.CreationistProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.equipment.armor.BacktankUtil;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = BacktankUtil.class, remap = false)
abstract class BacktankWorkMixin {
    @WrapMethod(method = "consumeAir")
    private static void auram$meteredAir(LivingEntity user, ItemStack tank, float amount, Operation<Void> original) {
        if (!(user instanceof ServerPlayer player) || !Float.isFinite(amount) || amount <= 0) {
            original.call(user, tank, amount);
            return;
        }
        float before = BacktankUtil.getAir(tank);
        original.call(user, tank, CreationistAdaptations.airCharge(player, amount));
        if (BacktankUtil.getAir(tank) < before) {
            CreationistProgress.work(player, "gear/air", 16, 1, 24);
        }
    }
}
