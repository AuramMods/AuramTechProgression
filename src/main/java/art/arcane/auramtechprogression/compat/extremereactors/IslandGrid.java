package art.arcane.auramtechprogression.compat.extremereactors;

import art.arcane.auramtechprogression.compat.extremereactors.ExtremismAdaptations.Perk;
import art.arcane.auramtechprogression.compat.extremereactors.PlantControls.Link;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import it.zerono.mods.extremereactors.gamecontent.multiblock.reactor.MultiblockReactor;
import it.zerono.mods.extremereactors.gamecontent.multiblock.reactor.part.ReactorPowerTapEntity;
import it.zerono.mods.zerocore.base.multiblock.part.io.power.IPowerPort;
import it.zerono.mods.zerocore.lib.data.WideAmount;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class IslandGrid {
    private static final Map<ServerPlayer, IslandGrid> grids = new WeakHashMap<>();
    private final Link<MultiblockReactor> critical;
    private final List<ReactorPowerTapEntity> order = new ArrayList<>();
    private boolean automatic;
    private int restored = Integer.MAX_VALUE;

    private IslandGrid(Link<MultiblockReactor> critical) {
        this.critical = critical;
    }

    static boolean mark(ServerPlayer player, ReactorPowerTapEntity tap, MultiblockReactor reactor) {
        var held = player.getMainHandItem();
        if (!tap.getPowerPortHandler().isActive()) return false;
        var link = new Link<>(tap, reactor);
        int rank = link.rank(player, Perk.WINDING);
        var grid = grids.get(player);
        if (rank > 0 && held.is(Items.REDSTONE_TORCH)) {
            if (grid != null && grid.critical.part() == tap) {
                clear(player);
                PlantControls.say(player, "Feed priority cleared.");
            } else {
                grids.put(player, new IslandGrid(link));
                PlantControls.say(player, "This feed gets power first.");
            }
        } else if (grid == null || grid.critical.machine() != reactor) return false;
        else if (rank >= 2 && held.is(Items.LEVER)) {
            grid.automatic = !grid.automatic;
            grid.restored = Integer.MAX_VALUE;
            PlantControls.say(player, grid.automatic ? "Other feeds cut below 20%." : "Other feeds reconnected.");
        } else if (rank == 3 && held.is(Items.REDSTONE) && grid.critical.part() != tap) {
            if (grid.order.remove(tap)) PlantControls.say(player, "Removed from restart order.");
            else if (grid.order.size() < 16) {
                grid.order.add(tap);
                PlantControls.say(player, "Restart position " + grid.order.size() + ".");
            } else PlantControls.say(player, "All 16 restart positions are in use.");
        } else return false;
        return true;
    }

    static void clear(ServerPlayer player) {
        grids.remove(player);
    }

    static void tick(ServerPlayer player) {
        var grid = grids.get(player);
        if (grid == null) return;
        int rank = grid.critical.rank(player, Perk.WINDING);
        if (rank == 0) clear(player);
        else if (grid.restored <= grid.order.size() && grid.critical.machine().getEnergyStoredPercentage() >= .4) {
            grid.restored = rank == 3 ? grid.restored + 1 : Integer.MAX_VALUE;
        }
    }

    public static WideAmount supply(MultiblockReactor reactor, WideAmount energy, Collection<? extends IPowerPort> taps, Operation<WideAmount> original) {
        if (grids.isEmpty() || energy.isZero()) return original.call(energy, taps);
        var player = ExtremismProgress.operator(reactor);
        var grid = grids.get(player);
        if (grid == null || grid.critical.machine() != reactor || !taps.contains(grid.critical.part())) return original.call(energy, taps);
        int rank = grid.critical.rank(player, Perk.WINDING);
        if (rank == 0) return original.call(energy, taps);
        var supplied = original.call(energy, List.of(grid.critical.part()));
        var remaining = energy.subtract(supplied);
        if (grid.automatic && rank >= 2 && reactor.getEnergyStoredPercentage() < .2) grid.restored = 0;
        if (remaining.isZero()) return supplied;
        var others = new ArrayList<IPowerPort>(taps);
        others.remove(grid.critical.part());
        if (rank >= 2 && grid.automatic && grid.restored <= grid.order.size()) {
            if (rank == 2) return supplied;
            others.retainAll(grid.order.subList(0, grid.restored));
        }
        return supplied.add(original.call(remaining, others));
    }
}
