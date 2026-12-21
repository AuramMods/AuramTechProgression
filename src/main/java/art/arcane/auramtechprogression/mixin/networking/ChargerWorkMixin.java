package art.arcane.auramtechprogression.mixin.networking;

import appeng.api.implementations.items.IAEItemPowerStorage;
import appeng.blockentity.misc.ChargerBlockEntity;
import art.arcane.auramtechprogression.compat.networking.NetworkingProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import appeng.core.definitions.AEItems;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ChargerBlockEntity.class, remap = false)
abstract class ChargerWorkMixin {
    @Unique private java.util.UUID networking$operator;
    @Unique private ItemStack networking$compass;

    @WrapMethod(method = "activate")
    private void networking$input(Player actor, Operation<Void> original) {
        var inventory = ((ChargerBlockEntity) (Object) this).getInternalInventory();
        boolean empty = inventory.getStackInSlot(0).isEmpty();
        original.call(actor);
        if (actor instanceof ServerPlayer && empty && inventory.getStackInSlot(0).is(Items.COMPASS)) {
            networking$operator = actor.getUUID();
            networking$compass = inventory.getStackInSlot(0);
        }
    }

    @WrapMethod(method = "doWork")
    private void networking$committedCharge(int elapsedTicks, Operation<Void> original) {
        var charger = (ChargerBlockEntity) (Object) this;
        var inventory = charger.getInternalInventory();
        ItemStack input = inventory.getStackInSlot(0);
        var player = input.isEmpty() ? null : NetworkingProgress.owner(charger.getMainNode().getNode());
        boolean personal = input == networking$compass && input.is(Items.COMPASS);
        double before = input.getItem() instanceof IAEItemPowerStorage device ? device.getAECurrentPower(input) : 0;
        original.call(elapsedTicks);
        ItemStack result = inventory.getStackInSlot(0);
        if (personal && AEItems.METEORITE_COMPASS.isSameAs(result)) {
            var actor = charger.getLevel().getPlayerByUUID(networking$operator);
            NetworkingProgress.work(actor, "compass/charged", 10, "compass", 0, 0);
        }
        if (result != networking$compass) networking$compass = null;
        if (result.isEmpty() || player == null) return;
        if (!input.is(result.getItem())) {
            NetworkingProgress.work(player, "charger/work", 10, "charger", 0, 0);
            NetworkingProgress.product(player, "charge", result, 7);
        } else if (result.getItem() instanceof IAEItemPowerStorage device && device.getAECurrentPower(result) > before) {
            NetworkingProgress.work(player, "charger/work", 10, "charger", 0, 0);
            NetworkingProgress.work(player, "charger/device", 8, "charge_tools", 1, 14);
        }
    }
}
