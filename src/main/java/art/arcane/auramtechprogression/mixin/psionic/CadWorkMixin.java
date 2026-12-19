package art.arcane.auramtechprogression.mixin.psionic;

import art.arcane.auramtechprogression.compat.psionic.PsionicProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vazkii.psi.api.cad.ICAD;
import vazkii.psi.api.spell.SpellContext;
import vazkii.psi.api.spell.piece.PieceCraftingTrick;
import vazkii.psi.common.core.handler.PlayerDataHandler.PlayerData;
import vazkii.psi.common.item.ItemCAD;

import java.util.function.Consumer;

@Mixin(value = ItemCAD.class, remap = false)
abstract class CadWorkMixin {
    @WrapOperation(method = "craft", at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/ItemEntity;setItem(Lnet/minecraft/world/item/ItemStack;)V"),
            @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/ItemEntity;m_32045_(Lnet/minecraft/world/item/ItemStack;)V")
    }, require = 1)
    private void auram$convertedStack(ItemEntity entity, ItemStack result, Operation<Void> original, ItemStack cad,
                                      Player actor, PieceCraftingTrick trick) {
        ItemStack before = entity.getItem();
        original.call(entity, result);
        ItemStack after = entity.getItem();
        if (!after.isEmpty() && !ItemStack.isSameItemSameTags(before, after)) PsionicProgress.converted(actor, after);
    }

    @WrapOperation(method = "cast(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lvazkii/psi/common/core/handler/PlayerDataHandler\u0024PlayerData;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;IIFLjava/util/function/Consumer;I)Ljava/util/Optional;",
            at = @At(value = "INVOKE", target = "Lvazkii/psi/common/core/handler/PlayerDataHandler\u0024PlayerData;deductPsi(IIZ)V"), require = 1)
    private static void auram$reserveSpent(PlayerData data, int cost, int cooldown, boolean sync, Operation<Void> original,
                                           Level level, Player player, PlayerData ignored, ItemStack bullet, ItemStack stack,
                                           int nativeCooldown, int particles, float sound, Consumer<SpellContext> callback, int reservoir) {
        if (level.isClientSide || !(stack.getItem() instanceof ICAD cad)) {
            original.call(data, cost, cooldown, sync);
            return;
        }
        int stored = cad.getStoredPsi(stack);
        original.call(data, cost, cooldown, sync);
        if (stored > 0 && cad.getStoredPsi(stack) < stored) {
            PsionicProgress.reserveSpent(player);
        }
    }
}
