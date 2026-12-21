package art.arcane.auramtechprogression.compat.projectred;

import codechicken.multipart.api.part.MultiPart;
import mrtjp.projectred.api.IScrewdriver;
import mrtjp.projectred.integration.GateType;
import mrtjp.projectred.integration.item.BaseGatePartItem;
import mrtjp.projectred.integration.part.GatePart;
import mrtjp.projectred.integration.part.RedstoneGatePart;
import mrtjp.projectred.integration.part.SimpleGatePart;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static art.arcane.auramtechprogression.compat.projectred.ElectricianAdaptations.Perk.SERVICE;
import static art.arcane.auramtechprogression.compat.projectred.ElectricianControls.tell;

public final class LiveBypass {
    private static final Map<RedstoneGatePart, Bridge> ACTIVE = new IdentityHashMap<>();
    private static final Map<GatePart, SimpleGatePart> REPLACEMENTS = new IdentityHashMap<>();

    public interface Ports {
        int auram$inputs();
        int auram$outputMask();
    }

    private record Swap(GateType type, int inputs, long tick) {}
    private record Bridge(UUID owner, boolean lifted, int strength, Swap swap) {}

    private LiveBypass() {}

    public static int output(RedstoneGatePart gate, int normal) {
        var bridge = ACTIVE.get(gate);
        return bridge == null ? normal : bridge.strength;
    }

    static boolean use(ServerPlayer player, MultiPart part, int rank) {
        if (!(part instanceof SimpleGatePart gate) || !(((Object) gate) instanceof Ports ports)) return false;
        var main = player.getMainHandItem();
        var off = player.getOffhandItem();
        if (!(main.getItem() instanceof IScrewdriver tool) || !tool.canUse(player, main)) return false;
        Bridge bridge = ACTIVE.get(gate);
        if (bridge != null && !bridge.owner.equals(player.getUUID())) return false;
        if (off.is(Items.REDSTONE)) {
            if (bridge != null) {
                release(gate);
                tell(player, "Bypass disconnected.");
            } else {
                if (ACTIVE.values().stream().anyMatch(active -> active.owner.equals(player.getUUID()))) {
                    tell(player, "Sneak-use the screwdriver with redstone offhand to release your existing bridge first.");
                    return true;
                }
                ACTIVE.put(gate, new Bridge(player.getUUID(), false, ports.auram$inputs() != 0 ? 15 : 0, null));
                notifyWires(gate);
                tell(player, "Bridged. Repeat to release. At II, sneak-use the screwdriver with a Buffer Gate offhand to lift.");
            }
            tool.damageScrewdriver(player, main);
            return true;
        }
        if (!(off.getItem() instanceof BaseGatePartItem item)) return false;
        if (bridge == null || rank < 2 || !bridge.lifted && (item.getGateType() != GateType.BUFFER || ports.auram$outputMask() != 1)) {
            tell(player, "Bridge a single-output gate first. At II, sneak-use the screwdriver with a Buffer Gate offhand.");
        } else if (!bridge.lifted) {
            swap(player, gate, bridge, GateType.BUFFER, true);
        } else if (rank >= 3 && item.getGateType().newPart() instanceof SimpleGatePart) {
            var pending = new Swap(item.getGateType(), ports.auram$inputs(), player.level().getGameTime());
            ACTIVE.put(gate, new Bridge(bridge.owner, true, bridge.strength, pending));
            tell(player, "Keep holding both items until the inputs settle.");
        } else tell(player, "At III, sneak-use the screwdriver with a simple replacement gate offhand.");
        return true;
    }

    private static void swap(ServerPlayer player, SimpleGatePart gate, Bridge bridge, GateType type, boolean lift) {
        ItemStack stock = player.getOffhandItem();
        var main = player.getMainHandItem();
        if (!(main.getItem() instanceof IScrewdriver tool) || !tool.canUse(player, main) || !stock.is(type.getItem())
                || stock.hasTag() || !player.canReach(gate.pos(), 0) || !ElectricianControls.nearby(player, gate, SERVICE, lift ? 2 : 3)) return;
        var replacement = (SimpleGatePart) type.newPart();
        replacement.setSide(gate.getSide());
        replacement.setRotation(gate.getRotation());
        if (lift) replacement.setShape(3);
        if (!gate.tile().canReplacePart(gate, replacement)) return;
        var removed = gate.getGateType().makeStack();
        if (lift) ACTIVE.put(replacement, new Bridge(bridge.owner, true, bridge.strength, null));
        ACTIVE.remove(gate);
        stock.shrink(1);
        REPLACEMENTS.put(gate, replacement);
        try {
            gate.tile().remPart(gate);
        } finally {
            REPLACEMENTS.remove(gate);
        }
        player.getInventory().placeItemBackInInventory(removed);
        tool.damageScrewdriver(player, main);
        notifyWires(replacement);
        tell(player, lift ? "Lifted. Buffer holding " + bridge.strength + "." : "Reconnected on a quiet tick.");
    }

    public static void refillSlot(GatePart gate) {
        if (gate.level().isClientSide) return;
        var replacement = REPLACEMENTS.remove(gate);
        if (replacement != null) gate.tile().addPart_impl(replacement);
    }

    static void tick(MinecraftServer server) {
        if (ACTIVE.isEmpty()) return;
        for (var gate : List.copyOf(ACTIVE.keySet())) {
            Bridge bridge = ACTIVE.get(gate);
            if (bridge == null) continue;
            var player = server.getPlayerList().getPlayer(bridge.owner);
            if (player == null || !ElectricianControls.nearby(player, gate, SERVICE, bridge.lifted ? 2 : 1)) {
                release(gate);
                continue;
            }
            int inputs = ((Ports) gate).auram$inputs();
            if (!bridge.lifted && bridge.strength != (inputs == 0 ? 0 : 15)) {
                ACTIVE.put(gate, new Bridge(bridge.owner, false, inputs == 0 ? 0 : 15, null));
                notifyWires(gate);
            }
            var swap = bridge.swap;
            if (swap == null) continue;
            long now = player.level().getGameTime();
            if (now <= swap.tick) continue;
            if (inputs != swap.inputs) {
                ACTIVE.put(gate, new Bridge(bridge.owner, true, bridge.strength, new Swap(swap.type, inputs, now)));
            } else {
                ACTIVE.put(gate, new Bridge(bridge.owner, true, bridge.strength, null));
                swap(player, (SimpleGatePart) gate, bridge, swap.type, false);
            }
        }
    }

    private static void release(RedstoneGatePart gate) {
        ACTIVE.remove(gate);
        if (gate.hasTile() && !gate.tile().isRemoved() && gate.level().hasChunkAt(gate.pos())) notifyWires(gate);
    }

    static void notifyWires(RedstoneGatePart gate) {
        gate.tile().internalPartChange(gate);
        gate.notifyExternals(15);
    }
}
