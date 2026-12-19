package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistAdaptations;
import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.item.infinity.ItemInfinity;
import com.buuz135.industrial.item.infinity.item.ItemInfinityDrill;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ItemInfinityDrill.class, remap = false)
abstract class InfinityDrillWorkMixin {
    @WrapOperation(method = "lambda$mineBlock$1", at = @At(value = "INVOKE",
            target = "Lcom/buuz135/industrial/item/infinity/item/ItemInfinityDrill;consumeFuel(Lnet/minecraft/world/item/ItemStack;)V"))
    private void auram$paidWork(ItemInfinityDrill tool, ItemStack toolStack, Operation<Void> original,
                                @Local(argsOnly = true) LivingEntity user) {
        long energy = ItemInfinity.getPowerFromStack(toolStack);
        int fuel = tool.getFuelFromStack(toolStack);
        original.call(tool, toolStack);
        if (!(user instanceof ServerPlayer player)
                || (energy <= ItemInfinity.getPowerFromStack(toolStack) && fuel <= tool.getFuelFromStack(toolStack))) return;
        IndustrialistAdaptations.recoverCharge(player, tool, toolStack, energy, fuel);
        IndustrialistProgress.tool(player, "tools/mining", 18);
        IndustrialistProgress.tool(player, "tools/drill", 15);
    }
}
