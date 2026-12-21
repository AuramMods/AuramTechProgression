package art.arcane.auramtechprogression.compat.projectred;

import codechicken.multipart.api.part.MultiPart;
import mrtjp.projectred.fabrication.editor.EditorDataUtils;
import mrtjp.projectred.fabrication.engine.ICSimulationContainer;
import mrtjp.projectred.fabrication.engine.PRFabricationEngine;
import mrtjp.projectred.fabrication.part.FabricatedGatePart;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static art.arcane.auramtechprogression.compat.projectred.ElectricianAdaptations.Perk;
import static art.arcane.auramtechprogression.compat.projectred.ElectricianControls.tell;

public final class Fabrication {
    private static final int LENGTH = 20;
    private static final String SAVED = "auram.electrician.test";
    private static final Map<UUID, Recording> RECORDINGS = new HashMap<>();
    private static final Map<FabricatedGatePart, Socket> SOCKETS = new IdentityHashMap<>();

    public interface Live {
        ICSimulationContainer auram$circuit();
    }

    private record Socket(UUID owner, ItemStack item, ICSimulationContainer spare, int mode) {}

    private static final class Recording {
        final FabricatedGatePart gate;
        final long[] inputs = new long[LENGTH];
        int size;

        Recording(FabricatedGatePart gate) {
            this.gate = gate;
        }
    }

    private Fabrication() {}

    private static ICSimulationContainer simulation(CompoundTag design) {
        var circuit = new ICSimulationContainer();
        circuit.setFlatMap(PRFabricationEngine.instance.deserializeFlatMap(design.getString("flat_map")));
        return circuit;
    }

    private static long ports(ICSimulationContainer circuit, boolean inputs) {
        long value = 0;
        for (int port = 3; port >= 0; port--) {
            short bits = inputs ? circuit.getInput(port) : circuit.getOutput(port);
            value = value << 16 | bits & 65535L;
        }
        return value;
    }

    private static String display(long signal) {
        return "%04x %04x %04x %04x".formatted(signal & 65535, signal >>> 16 & 65535, signal >>> 32 & 65535, signal >>> 48);
    }

    private static long step(ICSimulationContainer circuit, long inputs, long time) {
        for (int port = 0; port < 4; port++) circuit.setInput(port, (short) (inputs >>> (16 * port)));
        circuit.pushInputs(15);
        circuit.setSystemTime(time);
        circuit.pushTime();
        circuit.simulate();
        circuit.pullOutputs();
        return ports(circuit, false);
    }

    static long[] run(CompoundTag design, long[] inputs) {
        var circuit = simulation(design);
        var results = new long[inputs.length];
        for (int tick = 0; tick < inputs.length; tick++) results[tick] = step(circuit, inputs[tick], tick);
        return results;
    }

    static boolean use(ServerPlayer player, MultiPart part, Perk power, int rank) {
        if (!(part instanceof FabricatedGatePart gate)) return false;
        var held = player.getMainHandItem().getTag();
        var installed = gate.getItem().getTag();
        var off = player.getOffhandItem();
        if (gate.hasRuntimeError() || !EditorDataUtils.canFabricate(held) || !EditorDataUtils.canFabricate(installed)) {
            tell(player, "Recompile both designs before testing.");
        } else if (power == Perk.PLOT) {
            MaskLayout.project(player, gate.pos(), held, installed, rank, off.is(Items.PAPER));
        } else if (!held.getCompound("io_spec").equals(installed.getCompound("io_spec"))) {
            tell(player, "The input and output ports must match.");
        } else if (power == Perk.ETCH) {
            RECORDINGS.put(player.getUUID(), new Recording(gate));
            tell(player, "Recording inputs for 20 ticks.");
        } else if (power == Perk.PACKAGE) {
            socket(player, gate, held, installed, rank);
        }
        return true;
    }

    private static CompoundTag persisted(ServerPlayer player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
    }

    private static void store(ServerPlayer player, CompoundTag data) {
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, data);
    }

    static void replay(ServerPlayer player, int rank) {
        var die = player.getMainHandItem().getTag();
        if (!EditorDataUtils.canFabricate(die)) return;
        var data = persisted(player);
        var clip = player.getPersistentData().getCompound("auram.electrician.clip");
        var saved = data.getCompound(SAVED);
        boolean saving = rank >= 3 && player.getOffhandItem().is(Items.PAPER);
        if (!saving && rank >= 3 && saved.contains("inputs") && !player.getOffhandItem().is(Items.CLOCK)) clip = saved;
        var inputs = clip.getLongArray("inputs");
        var expected = clip.getLongArray("outputs");
        if (inputs.length != LENGTH || expected.length != LENGTH || !clip.getCompound("ports").equals(die.getCompound("io_spec"))) {
            tell(player, "Record a matching circuit first.");
            return;
        }
        boolean stepping = rank >= 2 && player.getOffhandItem().is(Items.CLOCK);
        int index = 0;
        if (stepping) {
            index = Math.floorMod(clip.getInt("cursor"), LENGTH);
            clip.putInt("cursor", (index + 1) % LENGTH);
        } else while (index < LENGTH - 1 && inputs[index] == 0) index++;
        var results = run(die, inputs);
        tell(player, "Tick " + (index + 1) + " in " + display(inputs[index]) + " out " + display(results[index]));
        if (rank < 3 || stepping) return;
        int difference = Arrays.mismatch(expected, results);
        if (difference >= 0) {
            tell(player, "Failed tick " + (difference + 1) + ". Expected " + display(expected[difference]) + ", got " + display(results[difference]));
        } else if (saving) {
            data.put(SAVED, clip.copy());
            store(player, data);
            tell(player, "Saved 20 passing ticks for future revisions.");
        } else tell(player, "All 20 ticks passed.");
    }

    private static void socket(ServerPlayer player, FabricatedGatePart gate, CompoundTag held, CompoundTag installed, int rank) {
        var existing = SOCKETS.get(gate);
        if (existing != null && !existing.owner.equals(player.getUUID())) {
            tell(player, "Another player has clipped a spare here.");
            return;
        }
        int mode = 1;
        if (rank >= 3 && player.getOffhandItem().is(Items.COMPARATOR)) {
            var saved = persisted(player).getCompound(SAVED);
            var inputs = saved.getLongArray("inputs");
            var outputs = saved.getLongArray("outputs");
            if (inputs.length != LENGTH || outputs.length != LENGTH || !saved.getCompound("ports").equals(held.getCompound("io_spec"))) {
                tell(player, "Save a matching test first.");
                return;
            }
            if (!Arrays.equals(run(held, inputs), outputs)) {
                tell(player, "Spare failed the saved test. No switch.");
                return;
            }
            if (!Arrays.equals(run(installed, inputs), outputs)) mode = 3;
        } else if (rank >= 2 && player.getOffhandItem().is(Items.LEVER)) {
            if (existing == null || existing.mode == 1) mode = 2;
        } else if (existing != null) {
            disconnect(gate);
            tell(player, "Spare disconnected.");
            return;
        }
        for (var other : List.copyOf(SOCKETS.keySet())) {
            if (other != gate && SOCKETS.get(other).owner.equals(player.getUUID())) disconnect(other);
        }
        var item = player.getMainHandItem();
        var spare = existing != null && ItemStack.isSameItemSameTags(item, existing.item) ? existing.spare : simulation(held);
        var socket = new Socket(player.getUUID(), item.copy(), spare, mode);
        SOCKETS.put(gate, socket);
        compare(player, gate, socket, true);
        if (mode > 1 || existing != null && existing.mode > 1) LiveBypass.notifyWires(gate);
        tell(player, switch (mode) {
            case 3 -> "Original failed. Passing spare took over.";
            case 2 -> "Spare now drives the wires.";
            default -> "Original drives the wires. Repeat with empty offhand to detach.";
        });
    }

    public static ICSimulationContainer output(FabricatedGatePart gate, ICSimulationContainer normal) {
        if (!gate.hasTile() || gate.level().isClientSide) return normal;
        var socket = SOCKETS.get(gate);
        return socket == null || socket.mode == 1 ? normal : socket.spare;
    }

    private static void compare(ServerPlayer player, FabricatedGatePart gate, Socket socket, boolean initial) {
        var live = ((Live) gate).auram$circuit();
        long before = ports(socket.spare, false);
        long value = step(socket.spare, ports(live, true), live.getSystemTime());
        if (initial || before != value) {
            tell(player, "Original " + display(ports(live, false)) + " / spare " + display(value));
            if (!initial && socket.mode > 1) LiveBypass.notifyWires(gate);
        }
    }

    private static void disconnect(FabricatedGatePart gate) {
        var removed = SOCKETS.remove(gate);
        if (removed.mode > 1 && gate.hasTile() && !gate.tile().isRemoved() && gate.level().hasChunkAt(gate.pos())) LiveBypass.notifyWires(gate);
    }

    static void tick(MinecraftServer server) {
        RECORDINGS.entrySet().removeIf(entry -> {
            var player = server.getPlayerList().getPlayer(entry.getKey());
            var recording = entry.getValue();
            if (player == null || !ElectricianControls.nearby(player, recording.gate, Perk.ETCH, 1)) return true;
            var circuit = ((Live) recording.gate).auram$circuit();
            recording.inputs[recording.size++] = ports(circuit, true);
            if (recording.size < LENGTH) return false;
            var installed = recording.gate.getItem().getTag();
            var clip = new CompoundTag();
            clip.putLongArray("inputs", recording.inputs);
            clip.putLongArray("outputs", run(installed, recording.inputs));
            clip.put("ports", installed.getCompound("io_spec").copy());
            player.getPersistentData().put("auram.electrician.clip", clip);
            tell(player, "Captured. Use the die in air to replay from reset.");
            return true;
        });
        for (var gate : List.copyOf(SOCKETS.keySet())) {
            var socket = SOCKETS.get(gate);
            var player = server.getPlayerList().getPlayer(socket.owner);
            if (player == null || !ElectricianControls.nearby(player, gate, Perk.PACKAGE, socket.mode)
                    || !ItemStack.isSameItemSameTags(player.getMainHandItem(), socket.item)) disconnect(gate);
            else compare(player, gate, socket, false);
        }
    }
}
