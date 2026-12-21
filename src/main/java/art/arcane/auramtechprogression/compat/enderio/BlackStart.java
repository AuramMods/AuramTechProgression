package art.arcane.auramtechprogression.compat.enderio;

import art.arcane.auramtechprogression.compat.enderio.EnderAdaptations.Perk;
import com.enderio.enderio.content.conduits.type.energy.EnergyConduitConnectionConfig;
import com.enderio.enderio.content.machines.stirling_generator.StirlingGeneratorBlockEntity;
import com.enderio.enderio.foundation.block.entity.PoweredMachineBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

public final class BlackStart {
    private static final int CHARGE = 2000;
    private static final Map<ServerPlayer, Plan> plans = new WeakHashMap<>();
    private record Plan(StirlingGeneratorBlockEntity source, boolean reserve, Set<BlockPos> started) {}

    public static int limit(PoweredMachineBlockEntity machine, int request) {
        if (!(machine instanceof StirlingGeneratorBlockEntity generator) || plans.isEmpty()) return request;
        var owner = EnderProgress.owner(machine);
        var plan = plans.get(owner);
        if (plan == null || !plan.reserve || plan.source != generator || EnderTools.rank(owner, machine, Perk.DRAFT) < 2) return request;
        return Math.min(request, Math.max(0, generator.getEnergyStorage().getEnergyStored() - CHARGE));
    }

    static boolean tap(ServerPlayer player, StirlingGeneratorBlockEntity source, boolean reserve) {
        int rank = EnderTools.rank(player, source, Perk.DRAFT);
        if (rank == 0 || reserve && rank < 2) return false;
        var old = plans.remove(player);
        if (old != null && old.source == source && old.reserve == reserve) {
            EnderTools.say(player, "Startup plan canceled.");
            return true;
        }
        var plan = new Plan(source, reserve, new HashSet<>());
        if (reserve || rank == 3) plans.put(player, plan);
        if (reserve) EnderTools.say(player, "Saving 2,000 FE for startup.");
        if (!start(player, plan, rank) && !reserve) EnderTools.say(player, "No empty branch in reach or no charge.");
        return true;
    }

    private static boolean start(ServerPlayer player, Plan plan, int rank) {
        var storage = plan.source.getEnergyStorage();
        if (storage.getEnergyStored() == 0) return false;
        boolean restartSameBranch = rank == 2 && !plan.started.isEmpty();
        for (var route : BundleRoute.from(player, plan.source, Perk.DRAFT)) {
            var out = route.source();
            var in = route.destination();
            var pos = in.target().getBlockPos();
            if (plan.started.contains(pos) != restartSameBranch) continue;
            if (!(out.node().getConnectionConfig(out.side()) instanceof EnergyConduitConnectionConfig sending)
                    || !sending.canExtract(out.node()) || !(in.node().getConnectionConfig(in.side()) instanceof EnergyConduitConnectionConfig receiving)
                    || !receiving.canInsert(in.node()) || out.handler(ForgeCapabilities.ENERGY) == null) continue;
            var receiver = in.handler(ForgeCapabilities.ENERGY);
            if (receiver == null || !receiver.canReceive() || receiver.getEnergyStored() != 0) continue;
            int accepted = receiver.receiveEnergy(Math.min(CHARGE, storage.getEnergyStored()), true);
            if (accepted <= 0) continue;
            int sent = storage.takeEnergy(accepted);
            int used = receiver.receiveEnergy(sent, false);
            if (used < sent) storage.addEnergy(sent - used);
            if (used <= 0) continue;
            plan.started.add(pos);
            EnderTools.say(player, "Started " + pos.toShortString() + " with " + used + " FE.");
            return true;
        }
        return false;
    }

    static void clear(ServerPlayer player) {
        plans.remove(player);
    }

    static void tick(ServerPlayer player) {
        var plan = plans.get(player);
        if (plan == null) return;
        int rank = EnderTools.rank(player, plan.source, Perk.DRAFT);
        if (rank < (plan.reserve ? 2 : 3)) clear(player);
        else if (plan.source.getEnergyStorage().getEnergyStored() >= CHARGE) {
            if (rank == 3 && plan.started.size() < 64 && start(player, plan, rank)) return;
            if (!plan.reserve) clear(player);
            else if (rank == 2) start(player, plan, rank);
            else plan.started.clear();
        }
    }
}
