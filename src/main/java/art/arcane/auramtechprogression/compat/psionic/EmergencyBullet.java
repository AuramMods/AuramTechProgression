package art.arcane.auramtechprogression.compat.psionic;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import vazkii.psi.api.PsiAPI;
import vazkii.psi.api.cad.ICAD;
import vazkii.psi.api.cad.ISocketable;
import vazkii.psi.common.core.handler.PlayerDataHandler;
import vazkii.psi.common.item.ItemCAD;

import static art.arcane.auramtechprogression.compat.psionic.PsiControls.tell;
import static art.arcane.auramtechprogression.compat.psionic.PsionicAdaptations.Perk.RESERVE;

final class EmergencyBullet {
    private static final String KEY = "auram.emergency_bullet";

    private EmergencyBullet() {}

    private static CompoundTag bank(ServerPlayer player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(KEY);
    }

    private static void save(ServerPlayer player, CompoundTag bank) {
        var root = player.getPersistentData();
        var data = root.getCompound(Player.PERSISTED_NBT_TAG);
        if (bank.getInt("paid") == 0) data.remove(KEY);
        else data.put(KEY, bank);
        root.put(Player.PERSISTED_NBT_TAG, data);
    }

    static void use(ServerPlayer player, Item item, ItemStack cad, int rank) {
        var bank = bank(player);
        var device = (ICAD) cad.getItem();
        int paid = bank.getInt("paid");
        if (item == Items.SNOWBALL) {
            bank.remove("armed");
            bank.remove("first");
            bank.remove("second");
            refund(player, cad, bank);
        } else if (item == Items.GUNPOWDER || item == Items.REPEATER && rank >= 3) {
            boolean second = item == Items.REPEATER;
            if (second != bank.contains("first") || bank.contains("second")) {
                tell(player, "Bank a primary first. Use a snowball to close an existing reserve.");
                return;
            }
            var bullet = PsiControls.selected(cad);
            int price = PsiControls.price(player, cad, bullet);
            int extra = Math.max(0, price - paid);
            if (price <= 0 || device.getStoredPsi(cad) < extra) {
                tell(player, "Select a valid Basic spell and charge the battery. Additional Psi needed: " + extra);
                return;
            }
            int shortfall = device.consumePsi(cad, extra);
            if (shortfall != 0) {
                device.regenPsi(cad, extra - shortfall);
                return;
            }
            bank.putInt("paid", paid + extra);
            bank.put(second ? "second" : "first", bullet.serializeNBT());
            save(player, bank);
            tell(player, "Reserved " + (paid + extra) + " battery Psi. Keep the bullet socketed.");
        } else if (bank.contains("first") && item == Items.REDSTONE && rank >= 2) {
            bank.putBoolean("armed", !bank.getBoolean("armed"));
            tell(player, bank.getBoolean("armed") ? "Fall and fire triggers armed." : "Automatic trigger off.");
        } else if (item == Items.FLINT && rank > 0) fire(player, cad, bank, rank);
    }

    private static void refund(ServerPlayer player, ItemStack cad, CompoundTag bank) {
        int paid = bank.getInt("paid");
        var device = (ICAD) cad.getItem();
        int before = device.getStoredPsi(cad);
        if (paid > 0 && before >= 0) device.regenPsi(cad, paid);
        int left = paid - (device.getStoredPsi(cad) - before);
        bank.putInt("paid", left);
        save(player, bank);
        if (left > 0) tell(player, left + " Psi still banked. Make room and use a snowball to withdraw.");
    }

    static void tick(ServerPlayer player) {
        if (!player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).contains(KEY)) return;
        var state = PsiControls.session(player);
        boolean danger = player.isOnFire() || player.fallDistance >= 3;
        boolean triggered = danger && !state.danger;
        state.danger = danger;
        if (!triggered || state.casting) return;
        var bank = bank(player);
        var cad = PsiAPI.getPlayerCAD(player);
        int rank = PsionicAdaptations.rank(player, RESERVE);
        if (rank >= 2 && bank.getBoolean("armed") && !cad.isEmpty()) fire(player, cad, bank, rank);
    }

    private static void fire(ServerPlayer player, ItemStack cad, CompoundTag bank, int rank) {
        var state = PsiControls.session(player);
        if (state.casting || !bank.contains("first") || !ISocketable.isSocketable(cad)) return;
        var sockets = ISocketable.socketable(cad);
        for (String key : new String[]{"first", "second"}) {
            if (!bank.contains(key) || key.equals("second") && rank < 3) break;
            var expected = ItemStack.of(bank.getCompound(key));
            var bullet = sockets.getRadialMenuSlots().stream().map(sockets::getBulletInSocket)
                    .filter(stack -> ItemStack.matches(stack, expected)).findFirst().orElse(ItemStack.EMPTY);
            int price = PsiControls.price(player, cad, bullet);
            if (price <= 0 || price > bank.getInt("paid")) {
                tell(player, "Restore the socketed spell or refund the reserve.");
                return;
            }
            var trace = GhostCast.trace(PsiControls.context(player, cad, bullet), null);
            if (trace.miss()) continue;
            if (trace.failure() != null) {
                tell(player, trace.failure() + ". Reserve intact.");
                return;
            }
            state.casting = true;
            try {
                if (ItemCAD.cast(player.level(), player, PlayerDataHandler.get(player), bullet, cad, 40, 0, 0, context -> {
                    context.castFrom = InteractionHand.OFF_HAND;
                    context.customData.put("auram:prepared", true);
                }, price).isPresent()) {
                    bank.putInt("paid", bank.getInt("paid") - price);
                    bank.remove("armed");
                    bank.remove("first");
                    bank.remove("second");
                    refund(player, cad, bank);
                    tell(player, "Emergency Bullet fired " + key + " spell for " + price + " Psi.");
                }
            } finally {
                state.casting = false;
            }
            return;
        }
        tell(player, "No valid target. Reserve intact.");
    }
}
