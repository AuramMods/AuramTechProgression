package art.arcane.auramtechprogression.compat.integrator;

import art.arcane.auramtechprogression.compat.integrator.IntegratorAdaptations.Perk;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import org.cyclops.integrateddynamics.RegistryEntries;

import java.util.stream.Collectors;

final class AmberSnapshot {
    private static final String KEY = "auram.amber";

    static void tap(ServerPlayer player, BlockPos pos, int rank) {
        var crystal = player.getMainHandItem();
        if (crystal.getCount() != 1) {
            IntegratorControls.say(player, "Hold one Crystallized Menril Block.");
            return;
        }
        var record = crystal.getTagElement(KEY);
        if (player.getOffhandItem().is(Items.STICK)) {
            crystal.removeTagKey(KEY);
            IntegratorControls.say(player, "Cleared the reading.");
            return;
        }
        if (record != null && !matches(player, pos, record)) {
            IntegratorControls.say(player, "Use your original cable or hold a stick in your off hand to clear the reading.");
            return;
        }
        if (record != null && player.getOffhandItem().isEmpty() && rank == 3) {
            var history = record.getList("changes", Tag.TAG_COMPOUND);
            if (history.isEmpty()) {
                IntegratorControls.say(player, "No changes yet.");
                return;
            }
            int index = Math.floorMod(record.getInt("cursor") - 1, history.size());
            record.putInt("cursor", index);
            show(player, "Change " + (index + 1) + " of " + history.size(), history.getCompound(index));
            return;
        }
        var card = IntegratorControls.offhand(player);
        if (card == null || !card.isValid() || record != null && record.getInt("card") != card.getId()) {
            IntegratorControls.say(player, "Hold the same programmed card in your off hand.");
            return;
        }
        var sample = CircuitSurvey.sample(player, pos, Perk.AMBER, card.getId(), card);
        if (sample == null) {
            IntegratorControls.say(player, "No reading. Check the cable and card.");
            return;
        }
        if (record == null) {
            record = crystal.getOrCreateTagElement(KEY);
            record.putUUID("owner", player.getUUID());
            record.putString("world", player.level().dimension().location().toString());
            record.putLong("pos", pos.asLong());
            record.putInt("card", card.getId());
            record.putString("first", sample.result());
            IntegratorControls.say(player, "Saved #" + card.getId() + " = " + sample.result() + ". Tap again to compare.");
        } else {
            IntegratorControls.say(player, "Saved: " + record.getString("first") + ". Now: " + sample.result());
            if (rank >= 2 && record.getBoolean("frozen")) {
                show(player, "Frozen", record.getCompound("last"));
                if (!sample.failed()) record.remove("frozen");
            }
        }
        if (rank >= 2) save(player, record, sample, rank);
    }

    static void tick(ServerPlayer player) {
        var crystal = player.getMainHandItem();
        if (!crystal.is(RegistryEntries.BLOCK_CRYSTALIZED_MENRIL_BLOCK.asItem()) || crystal.getCount() != 1) return;
        var record = crystal.getTagElement(KEY);
        if (record == null || record.getBoolean("frozen")) return;
        var pos = BlockPos.of(record.getLong("pos"));
        if (!matches(player, pos, record)) return;
        var card = IntegratorControls.offhand(player);
        if (card == null || !card.isValid() || record.getInt("card") != card.getId()) return;
        int rank = IntegratorControls.rank(player, pos, Perk.AMBER);
        if (rank < 2 || !player.level().getBlockState(pos).is(RegistryEntries.BLOCK_CABLE)) return;
        var sample = CircuitSurvey.sample(player, pos, Perk.AMBER, card.getId(), card);
        if (sample != null) save(player, record, sample, rank);
    }

    private static boolean matches(ServerPlayer player, BlockPos pos, CompoundTag record) {
        return record.hasUUID("owner") && player.getUUID().equals(record.getUUID("owner")) && pos.asLong() == record.getLong("pos")
                && player.level().dimension().location().toString().equals(record.getString("world"));
    }

    private static void save(ServerPlayer player, CompoundTag record, CircuitReplay.Sample sample, int rank) {
        if (record.getBoolean("frozen")) return;
        var frame = new CompoundTag();
        frame.putString("result", sample.result());
        frame.putString("inputs", sample.inputs().entrySet().stream().map(entry -> "#" + entry.getKey() + " = " + entry.getValue())
                .collect(Collectors.joining(", ")));
        if (frame.equals(record.getCompound("last"))) return;
        if (rank == 3 && record.contains("last")) {
            var changes = record.getList("changes", Tag.TAG_COMPOUND);
            if (changes.size() >= 10) changes.remove(0);
            changes.add(record.getCompound("last"));
            record.put("changes", changes);
            record.putInt("cursor", changes.size());
        }
        record.put("last", frame);
        if (sample.failed()) {
            record.putBoolean("frozen", true);
            show(player, "Frozen", frame);
        }
    }

    private static void show(ServerPlayer player, String title, CompoundTag frame) {
        IntegratorControls.say(player, title + ": " + frame.getString("result") + ". Inputs: " + frame.getString("inputs"));
    }
}
