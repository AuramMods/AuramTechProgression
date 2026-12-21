package art.arcane.auramtechprogression.compat.quantum;

import art.arcane.auramtechprogression.mixin.quantum.ComputerAccess;
import com.acikek.qcraft.block.quantum_computer.QuantumComputer;
import com.acikek.qcraft.block.quantum_computer.QuantumComputerBlockEntity;
import com.acikek.qcraft.world.state.QBlockData;
import com.acikek.qcraft.world.state.QuantumComputerData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

import java.lang.ref.WeakReference;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import static art.arcane.auramtechprogression.compat.quantum.QuantumAdaptations.Perk.*;
import static art.arcane.auramtechprogression.compat.quantum.QuantumAdaptations.permits;
import static art.arcane.auramtechprogression.compat.quantum.QuantumControls.tell;

public final class Freight {
    private record Bays(BoundingBox local, BoundingBox remote) {}
    private record Load(Map<BlockPos, BlockState> blocks) {
        String summary() {
            if (blocks.isEmpty()) return "empty";
            var totals = blocks.values().stream().collect(Collectors.groupingBy(state -> state.getBlock().getName().getString(),
                    LinkedHashMap::new, Collectors.counting()));
            return blocks.size() + " blocks: " + totals.entrySet().stream().limit(12)
                    .map(entry -> entry.getValue() + " × " + entry.getKey()).collect(Collectors.joining(", "))
                    + (totals.size() > 12 ? " …" : "");
        }
    }
    private record Manifest(Bays bays, Load local, Load remote) {
        boolean incoming() { return local.blocks.isEmpty() && !remote.blocks.isEmpty(); }
    }

    private static final ThreadLocal<Bays> LAYOUT = new ThreadLocal<>();
    private WeakReference<QuantumComputerBlockEntity> home = new WeakReference<>(null);
    private WeakReference<QuantumComputerBlockEntity> far = new WeakReference<>(null);
    private Manifest seal;
    private long deadline;
    private boolean reserve;
    private boolean protect;
    private boolean signal;
    private boolean returning;

    public static void platforms(BoundingBox source, BoundingBox target) {
        if (LAYOUT.get() != null) LAYOUT.set(new Bays(source, target));
    }

    private static Bays layout(ServerPlayer player, BlockPos pos) {
        LAYOUT.set(new Bays(null, null));
        try {
            if (ComputerAccess.status(player.serverLevel(), pos) != QuantumComputer.Status.READY) return null;
            return LAYOUT.get().local == null ? null : LAYOUT.get();
        } finally {
            LAYOUT.remove();
        }
    }

    private static QuantumComputerBlockEntity linked(ServerPlayer player, QuantumComputerBlockEntity computer) {
        var level = player.serverLevel();
        var data = QuantumComputerData.get(level);
        var location = data.locations.get(computer.getBlockPos()).orElse(null);
        var other = location == null ? null : data.frequencies.counterpart(location);
        return other != null && QuantumControls.permitted(player, other.pos, false)
                && level.getBlockEntity(other.pos) instanceof QuantumComputerBlockEntity target ? target : null;
    }

    private static Load read(ServerPlayer player, BoundingBox box, BlockPos center, boolean edit) {
        if ((long) box.getXSpan() * box.getYSpan() * box.getZSpan() > 4096) return null;
        var level = player.serverLevel();
        var blocks = new LinkedHashMap<BlockPos, BlockState>();
        var data = QBlockData.get(level);
        for (var pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (center.equals(pos)) continue;
            if (!QuantumControls.permitted(player, pos, edit) || data.locations.has(pos)) return null;
            var state = level.getBlockState(pos);
            if (state.hasBlockEntity()) return null;
            if (!state.isAir()) blocks.put(pos.immutable(), state);
        }
        return new Load(blocks);
    }

    private Manifest load(ServerPlayer player, boolean edit) {
        var computer = home.get();
        var target = far.get();
        if (computer == null || target == null || computer.isRemoved() || target.isRemoved() || !computer.stillValid(player)
                || linked(player, computer) != target || !QuantumControls.permitted(player, computer.getBlockPos(), edit)
                || !QuantumControls.permitted(player, target.getBlockPos(), edit)) return null;
        var bays = layout(player, computer.getBlockPos());
        if (bays == null) return null;
        var local = read(player, bays.local, computer.getBlockPos(), edit);
        var remote = read(player, bays.remote, target.getBlockPos(), edit);
        return local == null || remote == null ? null : new Manifest(bays, local, remote);
    }

    void use(ServerPlayer player, QuantumComputerBlockEntity computer, Item item, int rank) {
        var target = linked(player, computer);
        if (target == null) {
            tell(player, "Load the paired station first.");
            return;
        }
        if (home.get() != computer || far.get() != target) {
            home = new WeakReference<>(computer);
            far = new WeakReference<>(target);
            reserve = protect = signal = false;
            seal = null;
            deadline = 0;
        }
        if (item == Items.BLUE_ICE) {
            reserve = !reserve;
            tell(player, reserve ? "Blue Ice reserve linked to your inventory." : "Ice reserve off.");
            refill(player, computer);
        } else if (item == Items.GOLD_NUGGET && rank >= 2) {
            protect = !protect;
            tell(player, protect ? "Last charge reserved for incoming freight." : "Last charge released.");
        } else if (item == Items.REDSTONE_TORCH && rank >= 3) {
            signal = !signal;
            tell(player, signal ? "Return check on." : "Return check off.");
        } else if (item == Items.TRIPWIRE_HOOK && rank >= 2 && seal != null) {
            seal = null;
            tell(player, "Seal removed.");
        } else if (item == Items.HOPPER && rank >= 3) {
            deadline = deadline == 0 ? player.level().getGameTime() + 1200 : 0;
            tell(player, deadline == 0 ? "Return canceled." : "Waiting one minute for a clear receiving platform and return cargo.");
        } else if (item == Items.CHEST || item == Items.TRIPWIRE_HOOK && rank >= 2) {
            var load = load(player, false);
            if (load == null) tell(player, "Check access, pylons and cargo. Preview limit: 4,096 spaces per platform.");
            else {
                if (item == Items.TRIPWIRE_HOOK) seal = load;
                tell(player, (load == seal ? "Sealed. " : "") + "Here: " + load.local.summary() + " | There: " + load.remote.summary());
            }
        }
    }

    private static int charges(ItemStack cell) {
        return cell.is(com.acikek.qcraft.item.Items.COOLANT_CELL.get()) ? cell.getMaxDamage() - cell.getDamageValue() : 0;
    }

    private void refill(ServerPlayer player, QuantumComputerBlockEntity computer) {
        var cell = computer.getItem(0);
        if (!reserve || !cell.is(com.acikek.qcraft.item.Items.COOLANT_CELL.get()) || charges(cell) != 0
                || !permits(player, ICE, 1, computer.getBlockPos(), true) || !computer.stillValid(player)) return;
        for (var ice : player.getInventory().items) {
            if (!ice.is(Items.BLUE_ICE)) continue;
            ice.shrink(1);
            cell.setDamageValue(0);
            computer.setChanged();
            tell(player, "Refilled for one Blue Ice.");
            return;
        }
    }

    public static boolean departure(ServerPlayer player, QuantumComputerBlockEntity computer) {
        var session = QuantumControls.session(player);
        if (session == null || session.freight.home.get() != computer) return true;
        var control = session.freight;
        var pos = computer.getBlockPos();
        boolean sealed = control.seal != null && permits(player, COOLANT, 2, pos, false);
        boolean last = control.protect && permits(player, ICE, 2, pos, false);
        boolean checkReturn = control.signal && permits(player, ICE, 3, pos, false);
        if (sealed || last || checkReturn || control.returning) {
            var current = control.load(player, true);
            if (current == null || sealed && !current.equals(control.seal)) {
                tell(player, "Cargo, access or station changed. Check both platforms.");
                return false;
            }
            if (!current.incoming()) {
                if (control.returning) return false;
                if (checkReturn && charges(control.far.get().getItem(0)) < 1) {
                    var other = control.far.get().getBlockPos();
                    for (var nearby : player.serverLevel().players()) {
                        if (nearby == player || other.closerToCenterThan(nearby.position(), 16))
                            tell(nearby, "Departure held. Supply return coolant at " + other.toShortString() + ".");
                    }
                    return false;
                }
                if (last && charges(computer.getItem(0)) == 1) {
                    tell(player, "Last charge reserved. Empty this platform for incoming freight.");
                    return false;
                }
            }
        }
        control.refill(player, computer);
        return true;
    }

    public static void completed(ServerPlayer player, QuantumComputerBlockEntity computer, int[] size) {
        var session = QuantumControls.session(player);
        if (session == null || !session.freight.returning) QuantumProgress.swapped(player, size);
        if (session != null && session.freight.home.get() == computer) session.freight.seal = null;
    }

    void tick(ServerPlayer player) {
        var computer = home.get();
        if (computer == null || computer.isRemoved() || !player.level().hasChunkAt(computer.getBlockPos()) || !computer.stillValid(player)) {
            deadline = 0;
            return;
        }
        refill(player, computer);
        if (deadline == 0) return;
        if (deadline <= player.level().getGameTime() || !permits(player, COOLANT, 3, computer.getBlockPos(), true)) {
            deadline = 0;
            return;
        }
        var current = load(player, true);
        if (current == null || !current.incoming() || charges(computer.getItem(0)) == 0) return;
        var displacement = computer.getBlockPos().subtract(far.get().getBlockPos());
        for (var pos : current.remote.blocks.keySet()) {
            var dest = pos.offset(displacement);
            if (!player.level().getEntities((net.minecraft.world.entity.Entity) null, new AABB(dest), entity -> !entity.isSpectator()).isEmpty()) return;
        }
        deadline = 0;
        returning = true;
        try {
            var status = ComputerAccess.energize(player.serverLevel(), computer, player);
            tell(player, status == QuantumComputer.Status.READY ? "Return arrived." : "Return refused: " + status.text().getString());
        } finally {
            returning = false;
        }
    }
}
