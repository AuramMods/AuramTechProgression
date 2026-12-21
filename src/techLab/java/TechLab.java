package art.arcane.auram.playtest;

import art.arcane.adapt.platform.value.Id;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.*;

@Mod.EventBusSubscriber(modid="auram_adapt_playtest")
public final class TechLab {
    private static final Queue<String> queue = new ArrayDeque<>();
    private static final List<ServerPlayer> players = new ArrayList<>();
    private static final Map<ServerPlayer, Integer> teleports = new HashMap<>();
    private static final Map<Id,Integer> purchases = new LinkedHashMap<>();
    private static final Set<Id> locked = new HashSet<>();
    private static final List<String> evidence = new ArrayList<>();
    private static String group;
    private static int ticks;
    private static boolean done;
    private static boolean active;

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void start(ServerStartedEvent event) throws Exception {
        String tests = System.getProperty("auram.techLab", "");
        if (tests.isEmpty() || !Boolean.getBoolean("auram.disposable") || !event.getServer().isDedicatedServer()) return;
        active = true;
        queue.addAll(List.of(tests.split(",")));
        var loaded = new ArrayList<String>();
        for (var mod : ModList.get().getMods()) {
            if (!mod.getModId().startsWith("auram") && !mod.getModId().equals("adapt")) continue;
            var jar = mod.getOwningFile().getFile().getFilePath();
            var digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(jar));
            loaded.add(mod.getModId() + "\t" + jar.getFileName() + "\t" + HexFormat.of().formatHex(digest));
        }
        Files.write(Path.of("adapt-loaded.tsv"),loaded);
        if (ModList.get().isLoaded("auramorigins")) {
            var prepare = Playtest.class.getDeclaredMethod("prepareLanding",ServerStartedEvent.class);
            prepare.setAccessible(true);
            prepare.invoke(null,event);
        }
    }

    @SubscribeEvent
    public static void run(TickEvent.ServerTickEvent event) throws Exception {
        if (!active || event.phase != TickEvent.Phase.END) return;
        if (group == null) {
            group = queue.poll();
            if (group == null) {
                active = false;
                event.getServer().halt(false);
                return;
            }
            ticks = 0;
            evidence.clear();
            purchases.clear();
            locked.clear();
            done = false;
            LogUtils.getLogger().info("TECHLAB START {}",group);
        }
        try {
            Playtest.check(++ticks < 2200, "timeout at " + group);
            for (var actor : players) {
                var teleport = teleports.remove(actor);
                if (teleport != null) {
                    actor.connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(teleport));
                    actor.serverLevel().getChunkSource().move(actor);
                }
                actor.connection.tick();
            }
            switch (group) {
                case "T01" -> NetworkingFixture.tick(event);
                case "T03" -> DraconicFixture.tick(event);
                case "T04" -> EnderFixture.tick(event);
                case "T05" -> ExtremismFixture.tick(event);
                case "T06" -> EngineerFixture.tick(event);
                case "T07" -> IndustrialistFixture.tick(event);
                case "T08" -> CircuitSurveyFixture.tick(event);
                case "T09" -> MekanistFixture.tick(event);
                default -> throw new AssertionError(group);
            }
            if (!done) return;
            for (var entry : purchases.entrySet()) {
                Playtest.check(entry.getValue() == 3 && locked.contains(entry.getKey()),"Incomplete " + entry);
            }
            Files.write(Path.of(group+".trace"),evidence);
            LogUtils.getLogger().info("TECHLAB PASS {} {}",group,purchases);
        } catch (Throwable error) {
            Files.write(Path.of(group+".failure"),evidence);
            LogUtils.getLogger().error("TECHLAB FAIL " + group + " at " + ticks,error);
        }
        for (var actor : players) {
            if (!actor.isRemoved()) event.getServer().getPlayerList().remove(actor);
        }
        players.clear();
        teleports.clear();
        group = null;
    }

    static void track(ServerPlayer actor) { players.add(actor); }
    static void packet(ServerPlayer actor, Packet<?> packet) {
        if (packet instanceof ClientboundPlayerPositionPacket position) teleports.put(actor,position.getId());
    }

    static boolean ready() throws Exception {
        boolean arrived = true;
        for (var actor : players) arrived &= Playtest.profile(actor) != null && Playtest.enterOverworld(actor);
        if (!arrived) return false;
        int floor = switch(group) { case "T01" -> 96; case "T08" -> 64; default -> 121; };
        for (var pos : BlockPos.betweenClosed(-2,floor,0,22,floor,13)) {
            players.get(0).level().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        }
        for (var actor : players) actor.teleportTo(5.5, floor+1, 4.5);
        return true;
    }

    static void finish() { done = true; }
    @SubscribeEvent(priority=EventPriority.LOWEST, receiveCanceled=true)
    public static void stair(net.minecraftforge.event.level.BlockEvent.BreakEvent event) {
        if ("T07".equals(group)) observed("break " + event.getPos() + " state=" + event.getState() + " cancelled=" + event.isCanceled());
    }
    static void observed(String text) { evidence.add(ticks+"\tcheck\t"+text.replaceAll("[\\r\\n\\t]"," ")); }

    static void locked(ServerPlayer actor, Id id) {
        locked.add(id);
        evidence.add(ticks+"\tdenied\t"+id+"\t"+actor.getScoreboardName());
    }

    static void bought(ServerPlayer actor, Id id, int rank, Class<?> family, long knowledge, int power) {
        try {
            var type = Class.forName(family.getName()+"$Perk");
            var field = type.getDeclaredField("id");
            field.setAccessible(true);
            var benefit = family.getMethod("benefit", Player.class, type);
            for (var perk : type.getEnumConstants()) if (id.equals(field.get(perk))) {
                var prefs = Playtest.profile(actor).preferences();
                Playtest.check(rank == purchases.getOrDefault(id,0)+1, "purchase order " + id);
                Playtest.check((int) benefit.invoke(null,actor,perk) == rank, "inactive " + id);
                Playtest.check(prefs.set(id,"enabled","OFF") && (int) benefit.invoke(null,actor,perk) == 0, "mute " + id);
                Playtest.check(prefs.set(id,"enabled","ON") && (int) benefit.invoke(null,actor,perk) == rank, "restore " + id);
                purchases.put(id,rank);
                evidence.add(ticks+"\tpaid\t"+id+"\t"+rank+"\tactive="+rank+" muted=0 restored="+rank+"\t"+actor.getScoreboardName()+"\t"+knowledge+"\t"+power);
                return;
            }
            throw new AssertionError(id);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    static Object call(String name, String method, Object... args) {
        try { return invoke(Class.forName(name),method,args); }
        catch (ClassNotFoundException error) { throw new AssertionError(error); }
    }

    static Object invoke(Object receiver, String method, Object... args) {
        Class<?> type = receiver instanceof Class<?> owner ? owner : receiver.getClass();
        try {
            for (Method candidate : type.getDeclaredMethods()) {
                if (!candidate.getName().equals(method) || candidate.getParameterCount()!=args.length) continue;
                candidate.setAccessible(true);
                return candidate.invoke(receiver,args);
            }
            throw new NoSuchMethodException(type+"."+method);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
}
