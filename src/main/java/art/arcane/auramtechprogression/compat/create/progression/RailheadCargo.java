package art.arcane.auramtechprogression.compat.create.progression;

import com.simibubi.create.api.contraption.storage.item.MountedItemStorageWrapper;
import com.simibubi.create.content.logistics.crate.CreativeCrateMountedStorage;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import com.simibubi.create.content.schematics.requirement.ItemRequirement.StackRequirement;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class RailheadCargo {
    private record Slot(MountedItemStorageWrapper storage, int index) {
        ItemStack stack() {
            return storage.getStackInSlot(index);
        }
    }

    private record Debit(Slot slot, ItemStack before, int amount, boolean damage) {
        boolean take() {
            if (!ItemStack.matches(before, slot.stack())) return false;
            ItemStack taken = slot.storage.extractItem(slot.index, amount, false);
            if (taken.getCount() != amount || !ItemStack.isSameItemSameTags(taken, before)
                    || slot.stack().getCount() != before.getCount() - amount) {
                restore();
                return false;
            }
            if (damage && taken.getDamageValue() + 1 < taken.getMaxDamage()) {
                taken.setDamageValue(taken.getDamageValue() + 1);
                slot.storage.setStackInSlot(slot.index, taken);
            }
            return true;
        }

        void restore() {
            if (!ItemStack.matches(before, slot.stack())) slot.storage.setStackInSlot(slot.index, before);
        }
    }

    private final List<Debit> debits;
    private int paid;

    private RailheadCargo(List<Debit> debits) {
        this.debits = debits;
    }

    static RailheadCargo plan(List<MountedItemStorageWrapper> cargo, List<StackRequirement> requirements) {
        for (var storage : cargo) {
            if (storage.getSlots() > 4096 || storage.storages.values().stream().anyMatch(CreativeCrateMountedStorage.class::isInstance)) return null;
        }
        Map<Slot, Debit> plan = new LinkedHashMap<>();
        for (StackRequirement requirement : requirements) {
            boolean damage = requirement.usage == ItemRequirement.ItemUseType.DAMAGE;
            int remaining = damage ? 1 : requirement.stack.getCount();
            for (var storage : cargo) {
                for (int index = 0; index < storage.getSlots() && remaining > 0; index++) {
                    ItemStack stock = storage.getStackInSlot(index);
                    if (stock.isEmpty() || !requirement.matches(stock)) continue;
                    Slot slot = new Slot(storage, index);
                    Debit previous = plan.get(slot);
                    if (previous != null && (damage || previous.damage)) continue;
                    if (damage && (!stock.isDamageableItem() || stock.getCount() != 1)) continue;
                    int reserved = previous == null ? 0 : previous.amount;
                    int amount = Math.min(stock.getCount(), reserved + remaining);
                    if (amount <= reserved) continue;
                    ItemStack offered = storage.extractItem(index, amount, true);
                    if (offered.getCount() <= reserved || !ItemStack.isSameItemSameTags(offered, stock)) continue;
                    amount = Math.min(amount, offered.getCount());
                    plan.put(slot, new Debit(slot, stock.copy(), amount, damage));
                    remaining -= amount - reserved;
                }
                if (remaining == 0) break;
            }
            if (remaining != 0) return null;
        }
        return new RailheadCargo(new ArrayList<>(plan.values()));
    }

    boolean pay() {
        while (paid < debits.size()) {
            if (!debits.get(paid).take()) {
                refund();
                return false;
            }
            paid++;
        }
        return true;
    }

    public void refund() {
        while (paid > 0) debits.get(--paid).restore();
    }
}
