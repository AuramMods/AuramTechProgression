package art.arcane.auramtechprogression.compat.nuclear;

import art.arcane.auram.weather.OverworldWeather;
import art.arcane.auramprogression.visibility.AdaptActions;
import art.arcane.auramprogression.visibility.AdaptActions.Offer;
import art.arcane.auramtechprogression.mixin.nuclear.ScrubberSettingsAccess;
import nc.processor.RadiationScrubber;
import nc.radiation.ScrubberSettings;
import nc.radiation.WorldRadiation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static art.arcane.auramtechprogression.compat.nuclear.NuclearAdaptations.Perk.SCRUBBER;

public final class CleanRoom {
    private static final DustParticleOptions REACH = new DustParticleOptions(new Vector3f(.14f, .62f, 1), 1.5f);
    private static final DustParticleOptions ENTRY = new DustParticleOptions(new Vector3f(1, .34f, .02f), 1.7f);
    private static final Map<ServerLevel, CleanRoom> ROOMS = new IdentityHashMap<>();
    private record Setting(UUID owner, Direction fixed) {
        boolean followsWind() { return fixed == null; }
    }
    private final Map<RadiationScrubber, Setting> settings = new IdentityHashMap<>();
    private final Map<RadiationScrubber, ChunkPos> destinations = new IdentityHashMap<>();
    private final Map<ChunkPos, List<RadiationScrubber>> arrivals = new HashMap<>();
    private Map<ChunkPos, Double> lastFilters = Map.of();

    private CleanRoom() {}

    static void install() {
        AdaptActions.register("nuclear:scrub", player -> use(player, false), (player, phase) -> {
            if (phase == AdaptActions.Phase.START) use(player, true);
            return false;
        });
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(EventPriority.HIGH, CleanRoom::tick);
        bus.addListener(CleanRoom::unload);
    }

    private static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) ROOMS.remove(level);
    }

    static Direction upwind(Vec3 wind) {
        if (wind.horizontalDistanceSqr() < .01) return null;
        if (Math.abs(wind.x) >= Math.abs(wind.z)) return wind.x > 0 ? Direction.WEST : Direction.EAST;
        return wind.z > 0 ? Direction.NORTH : Direction.SOUTH;
    }

    private static Offer use(ServerPlayer player, boolean apply) {
        var hand = player.getMainHandItem();
        boolean link = hand.is(Items.REDSTONE);
        if (!hand.isEmpty() && !link && !NuclearProgress.ICON.equals(NuclearProgress.itemId(hand))) return null;
        int rank = NuclearAdaptations.rank(player, SCRUBBER);
        if (rank < (link ? 3 : hand.isEmpty() ? 1 : 2)) return null;
        var level = player.serverLevel();
        var pos = NuclearAccess.target(player);
        if (pos == null || !(level.getBlockEntity(pos) instanceof RadiationScrubber machine)
                || !NuclearAccess.allows(player, SCRUBBER, pos, !hand.isEmpty())) return null;
        var room = ROOMS.get(level);
        var current = room == null ? null : room.settings.get(machine);
        if (hand.isEmpty()) {
            if (machine.contribution() <= 0) return new Offer("Scrubber stopped. Check media, FE and exhaust.", false);
            var zone = room == null ? new ChunkPos(pos) : room.destinations.getOrDefault(machine, new ChunkPos(pos));
            if (apply) show(player, pos, zone);
            return new Offer("Show Scrubber footprint and incoming fallout", true);
        }
        if (current != null && !current.owner.equals(player.getUUID())) return new Offer("Another operator is directing this Scrubber", false);
        if (current != null && current.followsWind() == link) {
            if (apply) room.settings.remove(machine);
            return new Offer(link ? "Unlink Scrubber" : "Return Scrubber to its own chunk", true);
        }
        if (machine.contribution() <= 0 || !ScrubberSettings.radiationEnabled()) return new Offer("Start the Scrubber first", false);
        var owner = player.getUUID();
        if (current == null && room != null && room.settings.values().stream().filter(setting -> setting.owner.equals(owner)).count() >= 8) {
            return new Offer("Reset one of your 8 Scrubbers first", false);
        }
        Direction direction = upwind(OverworldWeather.falloutWind(level, pos));
        if (!link && direction == null) return new Offer("No wind. Cleaning here.", false);
        if (!link && !NuclearAccess.allows(player, SCRUBBER, pos.relative(direction, 16), true)) {
            return new Offer("Cannot direct this Scrubber upwind", false);
        }
        if (apply) {
            room = ROOMS.computeIfAbsent(level, ignored -> new CleanRoom());
            room.settings.put(machine, new Setting(owner, link ? null : direction));
            long linked = room.settings.values().stream().filter(setting -> setting.followsWind() && setting.owner.equals(owner)).count();
            player.displayClientMessage(Component.literal(link ? linked + " linked. " + (linked == 1 ? "Link a second Scrubber to track wind." : "Tracking wind.")
                    : "Cleaning one chunk " + direction.getName() + "."), true);
        }
        return new Offer(link ? "Link Scrubber to follow the wind" : "Aim Scrubber " + direction.getName(), true);
    }

    private static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        var room = ROOMS.get(level);
        if (room == null) return;
        room.refresh(level);
        if (room.settings.isEmpty()) ROOMS.remove(level);
    }

    private void refresh(ServerLevel level) {
        arrivals.clear();
        destinations.clear();
        var players = level.getServer().getPlayerList();
        var linked = new HashMap<UUID, Integer>();
        settings.entrySet().removeIf(entry -> {
            var machine = entry.getKey();
            var setting = entry.getValue();
            var operator = players.getPlayer(setting.owner);
            var pos = machine.getBlockPos();
            if (operator == null || operator.level() != level || !operator.isAlive() || operator.distanceToSqr(pos.getCenter()) > 4096
                    || machine.isRemoved() || !level.hasChunkAt(pos) || level.getBlockEntity(pos) != machine
                    || NuclearAdaptations.rank(operator, SCRUBBER) < (setting.followsWind() ? 3 : 2)
                    || !NuclearAccess.allows(operator, SCRUBBER, pos, true)) return true;
            if (setting.followsWind() && machine.contribution() > 0) linked.merge(setting.owner, 1, Integer::sum);
            return false;
        });
        var removal = new HashMap<ChunkPos, Double>();
        if (ScrubberSettings.radiationEnabled()) settings.forEach((machine, setting) -> {
            if (machine.contribution() <= 0) return;
            var pos = machine.getBlockPos();
            var side = setting.fixed;
            if (setting.followsWind()) {
                if (linked.getOrDefault(setting.owner, 0) < 2) return;
                side = upwind(OverworldWeather.falloutWind(level, pos));
            }
            if (side == null) return;
            var target = pos.relative(side, 16);
            if (!NuclearAccess.allows(players.getPlayer(setting.owner), SCRUBBER, target, true)) return;
            var zone = new ChunkPos(target);
            destinations.put(machine, zone);
            arrivals.computeIfAbsent(zone, ignored -> new ArrayList<>()).add(machine);
            removal.merge(zone, machine.contribution(), Double::sum);
        });
        if (ScrubberSettingsAccess.auram$nonlinear()) removal.replaceAll((zone, total) -> ScrubberSettingsAccess.auram$fraction(total));
        if (!lastFilters.equals(removal)) {
            OverworldWeather.airFilters(level, removal);
            lastFilters = removal;
        }
    }

    public static void route(ServerLevel level, ChunkPos chunk, List<RadiationScrubber> machines) {
        var room = ROOMS.get(level);
        if (room == null) return;
        machines.removeIf(room.destinations::containsKey);
        var incoming = room.arrivals.get(chunk);
        if (incoming != null) machines.addAll(incoming);
    }

    private static void show(ServerPlayer player, BlockPos origin, ChunkPos zone) {
        var level = player.serverLevel();
        var center = zone.getMiddleBlockPosition(origin.getY());
        var wind = upwind(OverworldWeather.falloutWind(level, center));
        double inside = WorldRadiation.rate(level, center);
        var incoming = new ArrayList<String>();
        for (var side : Direction.Plane.HORIZONTAL) {
            var neighbor = center.relative(side, 16);
            boolean measured = NuclearAccess.allows(player, SCRUBBER, neighbor, false);
            boolean enters = measured && WorldRadiation.rate(level, neighbor) > (side == wind ? 0 : inside);
            if (enters) incoming.add(side.getName());
            var edge = center.relative(side, 8);
            for (int step = -8; step <= 8; step += 2) {
                var point = edge.relative(side.getClockWise(), step);
                level.sendParticles(player, enters ? ENTRY : REACH, true, point.getX(), origin.getY() + .65, point.getZ(), 2, .1, .2, .1, 0);
            }
        }
        player.sendSystemMessage(Component.literal("Scrubber covers " + zone.getMinBlockX() + ", " + zone.getMinBlockZ() + " to "
                + zone.getMaxBlockX() + ", " + zone.getMaxBlockZ() + ". Upwind: " + (wind == null ? "calm" : wind.getName())
                + ". Incoming: " + (incoming.isEmpty() ? "none detected" : String.join(", ", incoming))
                + ". Airborne fallout: " + (OverworldWeather.transportedRadiation(level, center) > 0 ? "present" : "not detected")
                + ". Check reactor heat separately."));
    }
}
