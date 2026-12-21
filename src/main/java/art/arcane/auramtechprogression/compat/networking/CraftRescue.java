package art.arcane.auramtechprogression.compat.networking;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.features.IPlayerRegistry;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.blockentity.crafting.CraftingBlockEntity;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.crafting.execution.CraftingCpuLogic;
import art.arcane.auramtechprogression.compat.networking.NetworkingAdaptations.Perk;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public final class CraftRescue {
    private record Selection(CraftingBlockEntity cpu, UUID job, long until) {}
    private record Route(UUID player, Selection selection, PatternProviderBlockEntity provider, IPatternDetails pattern) {}
    private static final Map<ServerPlayer, Selection> SELECTIONS = new WeakHashMap<>();
    private static final Map<CraftingCpuLogic, Route> ROUTES = new WeakHashMap<>();

    static void clear(ServerPlayer player) {
        SELECTIONS.remove(player);
        ROUTES.values().removeIf(route -> route.player().equals(player.getUUID()));
    }

    static void tick(ServerPlayer player) {
        var selected = SELECTIONS.get(player);
        if (selected != null && (!valid(player, selected) || NetworkingAdaptations.benefit(player, Perk.ASSEMBLE) < 3)) clear(player);
    }

    private static List<IPatternDetails> pending(ServerPlayer player, CompoundTag job) {
        List<IPatternDetails> pending = new ArrayList<>();
        var tasks = job.getList("tasks", 10);
        for (int index = 0; index < Math.min(tasks.size(), 128); index++) {
            var tag = tasks.getCompound(index);
            if (tag.getLong("#craftingProgress") <= 0) continue;
            var pattern = PatternDetailsHelper.decodePattern(AEItemKey.fromTag(tag), player.level());
            if (pattern != null) pending.add(pattern);
        }
        return pending;
    }

    static void trace(ServerPlayer player, CraftingBlockEntity cpu, int rank) {
        var cluster = cpu.getCluster();
        if (cluster == null || !cluster.isActive() || !cluster.craftingLogic.hasJob()) {
            NetworkingTools.say(player, "No active job on this CPU.");
            return;
        }
        var logic = cluster.craftingLogic;
        var saved = new CompoundTag();
        logic.writeToNBT(saved);
        var job = saved.getCompound("job");
        if (!job.contains("playerId") || job.getInt("playerId") != IPlayerRegistry.getPlayerId(player)) {
            NetworkingTools.say(player, "Select a job you started.");
            return;
        }
        if (rank == 3) {
            clear(player);
            SELECTIONS.put(player, new Selection(cpu, logic.getLastLink().getCraftingID(), player.level().getGameTime() + 600));
        }
        var waiting = new HashSet<AEKey>();
        logic.getAllWaitingFor(waiting);
        var sample = player.getOffhandItem();
        if (rank >= 2 && !sample.isEmpty()) {
            var key = AEItemKey.of(sample);
            if (key != null && waiting.contains(key) && !key.matches(logic.getFinalJobOutput())) {
                int accepted = (int) logic.insert(key, sample.getCount(), Actionable.MODULATE);
                sample.shrink(accepted);
                NetworkingTools.say(player, "Supplied " + accepted + " " + key.getDisplayName().getString() + ".");
                return;
            }
        }
        for (var key : waiting) {
            NetworkingTools.say(player, "Waiting for " + logic.getWaitingFor(key) + " " + key.getDisplayName().getString() + " from a machine.");
            if (!key.matches(logic.getFinalJobOutput())) return;
        }
        for (var pattern : pending(player, job)) {
            String result = pattern.getPrimaryOutput().what().getDisplayName().getString();
            for (var input : pattern.getInputs()) {
                var options = input.getPossibleInputs();
                if (options.length == 0) continue;
                boolean stocked = false;
                for (var option : options) {
                    if (logic.getStored(option.what()) >= option.amount() * input.getMultiplier()) stocked = true;
                }
                if (!stocked) {
                    NetworkingTools.say(player, result + " needs " + options[0].what().getDisplayName().getString() + ".");
                    return;
                }
            }
            int scanned = 0;
            for (var provider : cluster.getGrid().getMachines(PatternProviderBlockEntity.class)) {
                if (++scanned > 128) break;
                if (provider.getLevel() != player.level() || !provider.getLogic().getAvailablePatterns().contains(pattern)
                        || !NetworkingAdaptations.access(player, Perk.ASSEMBLE, provider.getBlockPos())) continue;
                String status = !provider.getMainNode().isActive() ? "offline" : provider.getLogic().isBusy() ? "busy"
                        : "inputs ready. Check power and output space";
                NetworkingTools.say(player, result + " provider at " + provider.getBlockPos().toShortString() + ": " + status + ".");
                return;
            }
            NetworkingTools.say(player, "No nearby provider found for " + result + ". Check the pattern and its connection.");
            return;
        }
    }

    private static boolean valid(ServerPlayer player, Selection selected) {
        if (selected == null || player.level().getGameTime() >= selected.until()) return false;
        var cpu = selected.cpu();
        return cpu.getLevel() == player.level() && !cpu.isRemoved() && cpu.getCluster() != null
                && cpu.getCluster().craftingLogic.hasJob() && selected.job().equals(cpu.getCluster().craftingLogic.getLastLink().getCraftingID())
                && NetworkingAdaptations.access(player, Perk.ASSEMBLE, cpu.getBlockPos());
    }

    static void route(ServerPlayer player, PatternProviderBlockEntity provider) {
        var selected = SELECTIONS.get(player);
        if (!player.getOffhandItem().is(Items.STICK) || !valid(player, selected)
                || provider.getMainNode().getGrid() != selected.cpu().getCluster().getGrid() || !provider.getMainNode().isActive()) {
            NetworkingTools.say(player, "Tap your CPU first, then a powered provider on its grid with a stick in your off hand.");
            return;
        }
        var logic = selected.cpu().getCluster().craftingLogic;
        var saved = new CompoundTag();
        logic.writeToNBT(saved);
        for (var pattern : pending(player, saved.getCompound("job"))) {
            if (!provider.getLogic().getAvailablePatterns().contains(pattern)) continue;
            ROUTES.put(logic, new Route(player.getUUID(), selected, provider, pattern));
            NetworkingTools.say(player, "Pending copies of matching patterns will use this provider for up to 30 seconds.");
            return;
        }
        NetworkingTools.say(player, "No matching pending pattern. Work already sent will not run twice.");
    }

    public static Iterable<ICraftingProvider> providers(CraftingCpuLogic cpu, IPatternDetails pattern, Iterable<ICraftingProvider> normal) {
        var route = ROUTES.get(cpu);
        if (route == null || !route.pattern().equals(pattern)) return normal;
        var target = route.provider();
        if (target.isRemoved() || !(target.getLevel().getPlayerByUUID(route.player()) instanceof ServerPlayer player)
                || !valid(player, route.selection()) || NetworkingAdaptations.benefit(player, Perk.ASSEMBLE) < 3
                || !NetworkingAdaptations.access(player, Perk.ASSEMBLE, target.getBlockPos())) {
            ROUTES.remove(cpu);
            return normal;
        }
        for (var provider : normal) if (provider == target.getLogic()) return List.of(provider);
        return normal;
    }
}
