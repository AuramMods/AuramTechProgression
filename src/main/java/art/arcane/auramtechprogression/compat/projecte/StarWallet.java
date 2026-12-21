package art.arcane.auramtechprogression.compat.projecte;

import moze_intel.projecte.api.capabilities.block_entity.IEmcStorage.EmcAction;
import moze_intel.projecte.gameObjs.items.KleinStar;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import java.util.UUID;

import static art.arcane.auramtechprogression.compat.projecte.Alchemy.tell;
import static art.arcane.auramtechprogression.compat.projecte.EquivalenceAdaptations.Perk.KLEIN;

final class StarWallet {
    private static final String KEY = "wallet";
    private static final String SEAL = "auram.wallet";
    private static final String LENDER = "wallet_lender";

    private StarWallet() {}

    private static String item(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static boolean matches(ItemStack stack, CompoundTag wallet) {
        return stack.getTag() != null && stack.getTag().hasUUID(SEAL) && wallet.hasUUID("id")
                && stack.getTag().getUUID(SEAL).equals(wallet.getUUID("id")) && item(stack).equals(wallet.getString("type"));
    }

    static void use(ServerPlayer player, ItemStack stack, KleinStar star) {
        var wallet = EquivalenceProgress.state(player).getCompound(KEY);
        var sample = player.getOffhandItem();
        if (player.isShiftKeyDown() && sample.isEmpty() && item(stack).equals(wallet.getString("type"))
                && (matches(stack, wallet) || stack.getTag() == null || !stack.getTag().hasUUID(SEAL))) {
            long left = wallet.getLong("balance");
            if (star.insertEmc(stack, left, EmcAction.SIMULATE) != left) {
                tell(player, "Make room for " + Alchemy.emc(left) + " in this star first.");
                return;
            }
            long returned = star.insertEmc(stack, left, EmcAction.EXECUTE);
            wallet.putLong("balance", left - returned);
            if (returned != left) return;
            stack.removeTagKey(SEAL);
            stack.removeTagKey("auram.lender");
            EquivalenceProgress.save(player, data -> data.remove(KEY));
            tell(player, "Closed. Returned " + Alchemy.emc(returned));
            return;
        }
        if (EquivalenceAdaptations.rank(player, KLEIN) == 0) return;
        if (!wallet.isEmpty()) {
            if (matches(stack, wallet)) buy(player, player, wallet);
            else tell(player, "Sneak-use the sealed star or a replacement of the same tier with an empty offhand to close.");
            return;
        }
        if (!player.isShiftKeyDown()) return;
        if (stack.getTag() != null && stack.getTag().hasUUID(SEAL)) {
            if (sample.isEmpty() && stack.getTag().hasUUID("auram.lender")
                    && player.getUUID().equals(stack.getTag().getUUID("auram.lender"))) {
                stack.removeTagKey(SEAL);
                stack.removeTagKey("auram.lender");
            }
            return;
        }
        long price = Alchemy.price(player, sample);
        long stored = star.getStoredEmc(stack);
        if (price <= 0 || price > stored / sample.getCount()) {
            tell(player, "Hold a learned, affordable stack offhand to set the trip limit.");
            return;
        }
        var allowed = new CompoundTag();
        allowed.putBoolean(item(sample), true);
        for (int slot = 0; slot < 9; slot++) {
            var template = player.getInventory().getItem(slot);
            if (Alchemy.price(player, template) > 0) allowed.putBoolean(item(template), true);
        }
        long taken = star.extractEmc(stack, stored, EmcAction.EXECUTE);
        if (taken != stored) {
            star.insertEmc(stack, taken, EmcAction.EXECUTE);
            return;
        }
        var seal = UUID.randomUUID();
        stack.getOrCreateTag().putUUID(SEAL, seal);
        stack.getOrCreateTag().putUUID("auram.lender", player.getUUID());
        wallet.putUUID("id", seal);
        wallet.putString("type", item(stack));
        wallet.putLong("balance", taken);
        wallet.putLong("limit", price * sample.getCount());
        wallet.put("allowed", allowed);
        wallet.put("crew", new CompoundTag());
        EquivalenceProgress.save(player, data -> data.put(KEY, wallet));
        tell(player, "Limit: " + Alchemy.emc(wallet.getLong("limit")) + ". Lending list: " + allowed.getAllKeys());
    }

    static void lend(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer owner)
                || !(event.getTarget() instanceof ServerPlayer friend) || friend == owner || !owner.isShiftKeyDown()
                || !friend.isShiftKeyDown() || !friend.getMainHandItem().is(Items.PAPER) || !owner.canReach(friend, 0)
                || !(event.getItemStack().getItem() instanceof KleinStar) || !EquivalenceProgress.eligible(friend)) return;
        var wallet = EquivalenceProgress.state(owner).getCompound(KEY);
        if (!matches(event.getItemStack(), wallet)) return;
        var crew = wallet.getCompound("crew");
        var key = friend.getStringUUID();
        if (crew.contains(key) || crew.size() >= 4 || !EquivalenceAdaptations.permits(owner, KLEIN,
                crew.isEmpty() ? 2 : 3, friend.blockPosition(), false)) return;
        crew.putLong(key, 0);
        long share = wallet.getLong("limit") / crew.size();
        for (String member : crew.getAllKeys()) crew.putLong(member, share);
        EquivalenceProgress.save(friend, data -> data.putUUID(LENDER, owner.getUUID()));
        tell(owner, "Lent " + Alchemy.emc(share) + " each to " + crew.size() + " people.");
        tell(friend, "Use paper in air with an allowed item offhand. Share: " + Alchemy.emc(share)
                + ". Allowed: " + wallet.getCompound("allowed").getAllKeys());
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    static boolean borrow(ServerPlayer friend) {
        var data = EquivalenceProgress.state(friend);
        if (!data.hasUUID(LENDER) || !EquivalenceProgress.eligible(friend) || !friend.isAlive() || !friend.mayBuild()) return false;
        var owner = friend.server.getPlayerList().getPlayer(data.getUUID(LENDER));
        if (owner == null || owner.level() != friend.level()) return false;
        var wallet = EquivalenceProgress.state(owner).getCompound(KEY);
        var crew = wallet.getCompound("crew");
        if (!crew.contains(friend.getStringUUID()) || EquivalenceAdaptations.rank(owner, KLEIN) < (crew.size() > 1 ? 3 : 2)
                || owner.getInventory().items.stream().noneMatch(stack -> matches(stack, wallet))) return false;
        buy(owner, friend, wallet);
        return true;
    }

    private static void buy(ServerPlayer owner, ServerPlayer buyer, CompoundTag wallet) {
        var sample = buyer.getOffhandItem();
        var crew = wallet.getCompound("crew");
        String key = buyer.getStringUUID();
        long limit = wallet.getLong("limit");
        long cost = Alchemy.price(buyer, sample);
        if (cost == 0 || cost > limit || cost > wallet.getLong("balance") || !crew.isEmpty()
                && (cost > crew.getLong(key) || !wallet.getCompound("allowed").getBoolean(item(sample))
                || Alchemy.price(owner, sample) != cost)) {
            tell(buyer, "Check the item, knowledge and remaining allowance. The owner cannot spend while lending.");
            return;
        }
        int slot = buyer.getInventory().getFreeSlot();
        if (slot < 0 && sample.getCount() >= sample.getMaxStackSize()) {
            tell(buyer, "Make room first.");
            return;
        }
        wallet.putLong("limit", limit - cost);
        wallet.putLong("balance", wallet.getLong("balance") - cost);
        if (!crew.isEmpty()) crew.putLong(key, crew.getLong(key) - cost);
        if (sample.getCount() < sample.getMaxStackSize()) sample.grow(1);
        else buyer.getInventory().setItem(slot, new ItemStack(sample.getItem()));
        tell(buyer, "Allowance left: " + Alchemy.emc(crew.isEmpty() ? limit - cost : crew.getLong(key)));
    }
}
