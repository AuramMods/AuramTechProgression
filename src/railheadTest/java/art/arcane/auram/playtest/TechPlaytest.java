package art.arcane.auram.playtest;

import art.arcane.adapt.api.AdaptApi;
import art.arcane.adapt.api.addon.AdaptAddon;
import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.player.LearnOptions;
import art.arcane.adapt.api.player.LearnResult;
import art.arcane.adapt.api.policy.AdaptPolicies;
import art.arcane.adapt.api.preference.CommonPreferences;
import art.arcane.adapt.api.preference.CommonPreferences.Toggle;
import art.arcane.adapt.engine.player.EnginePlayerProfile;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auramprogression.AuramProgression;
import com.mojang.logging.LogUtils;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntSupplier;

@Mod.EventBusSubscriber(modid = "auramtechprogression")
public final class TechPlaytest {
    private static final List<String> SUITES = List.of("Electrician", "Equivalence", "Psionic", "Quantum",
            "Storagous", "Optimization", "Thermodynamics", "Forging", "Accounting").stream()
            .filter(TechPlaytest::selected).toList();
    private static final Map<ServerPlayer, Integer> TELEPORTS = new HashMap<>();
    private static final Map<ServerPlayer, Long> HOLDS = new HashMap<>();
    private static final Map<ServerPlayer, Integer> ARRIVED = new HashMap<>();
    private static boolean running;
    private static int current;
    private static int cooldown;

    public static boolean selected(String suite) {
        String requested = System.getProperty("auram.playtest", "");
        if (requested.isEmpty()) return Boolean.getBoolean(suite.toLowerCase(Locale.ROOT) + ".integration");
        return Boolean.getBoolean("auram.disposable") && (requested.equalsIgnoreCase(suite)
                || requested.equals("tech") && !suite.equals("Railhead"));
    }

    @Mod.EventBusSubscriber(modid = "auramtechprogression", bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Bootstrap {
        public static final class Power {}

        @SubscribeEvent
        public static void install(FMLCommonSetupEvent event) {
            if (SUITES.isEmpty()) return;
            event.enqueueWork(() -> {
                bootstrap();
                AdaptApi.addons().install(new AdaptAddon() {
                    @Override public String namespace() { return "techplaytest"; }
                    @Override public void register(ContentRegistrar registrar) {
                        var section = registrar.playerSection("power", Power.class, Power::new);
                        AdaptPolicies.powerBonus(section, ignored -> 6);
                    }
                });
            });
        }
    }

    public static BlockPos site(String suite) {
        int index = Math.max(0, SUITES.indexOf(suite));
        return new BlockPos(7 + 48 * (index % 3), 125, 7 + 48 * (index / 3));
    }

    public static boolean active(String suite, TickEvent.ServerTickEvent event) {
        return event.phase == TickEvent.Phase.END && cooldown == 0 && current < SUITES.size()
                && SUITES.get(current).equals(suite);
    }

    @SubscribeEvent
    public static void advance(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.START || cooldown == 0 || --cooldown > 0) return;
        var server = event.getServer();
        if (++current == SUITES.size()) {
            server.halt(false);
            return;
        }
        for (var actor : List.copyOf(ARRIVED.keySet())) server.getPlayerList().remove(actor);
        TELEPORTS.clear();
        HOLDS.clear();
        ARRIVED.clear();
    }

    public static void bootstrap() {
        running = true;
        if (!ModList.get().isLoaded("auram")) {
            AuramProgression.registerNetworks();
            AuramProgression.install();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void landing(ServerStartedEvent event) throws ReflectiveOperationException {
        if (!running || !ModList.get().isLoaded("auramorigins")) return;
        var level = event.getServer().overworld();
        var feet = new BlockPos(8, 185, 8);
        for (var pos : BlockPos.betweenClosed(feet.offset(-3, -1, -3), feet.offset(3, 3, 3))) {
            level.setBlockAndUpdate(pos, (pos.getY() < feet.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState());
        }
        var positions = new CompoundTag();
        for (String key : List.of("auram:kitchen_sink", "auram:arcane", "auram:aristocrat", "auram:hell", "auram:dune", "auram:umbral", "CloudCitadel")) {
            positions.putLong(key, feet.asLong());
        }
        var load = Class.forName("art.arcane.auram.origin.OriginPreparation").getDeclaredMethod("load", CompoundTag.class);
        load.setAccessible(true);
        level.getDataStorage().set("auram_origin_preparation", (SavedData) load.invoke(null, positions));
    }

    public static void join(ServerPlayer actor, Consumer<Packet<?>> receive) {
        var connection = new Connection(PacketFlow.SERVERBOUND) {
            @Override public void send(Packet<?> packet, PacketSendListener listener) {
                if (packet instanceof ClientboundPlayerPositionPacket position) TELEPORTS.put(actor, position.getId());
                receive.accept(packet);
            }

            @Override public boolean isMemoryConnection() { return true; }
            @Override public SocketAddress getRemoteAddress() { return new InetSocketAddress("127.0.0.1", 10000 + actor.getId()); }
        };
        new EmbeddedChannel(connection);
        actor.server.getPlayerList().placeNewPlayer(connection, actor);
    }

    public static boolean ready(ServerPlayer actor, Vec3 position) throws ReflectiveOperationException {
        if (actor.server.getTickCount() > 1200 || actor.isRemoved()) throw new AssertionError("Login: " + actor.getScoreboardName());
        Integer teleport = TELEPORTS.remove(actor);
        if (teleport != null) {
            actor.connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(teleport));
            actor.serverLevel().getChunkSource().move(actor);
        }
        actor.doTick();
        if (ARRIVED.containsKey(actor)) {
            actor.setDeltaMovement(Vec3.ZERO);
            actor.setPos(position);
            return actor.server.getTickCount() >= ARRIVED.get(actor) + 20;
        }
        var profile = AuramAdapt.profile(actor);
        if (profile == null || !profile.isReady()) return false;
        if (ModList.get().isLoaded("auramorigins")) {
            if (actor.level() != actor.server.overworld() || actor.isSpectator()) {
                long now = System.nanoTime();
                Long begin = HOLDS.get(actor);
                if (begin != null && now - begin < 1_600_000_000L) return false;
                var origin = Class.forName("art.arcane.auram.origin.OriginStart");
                var action = Class.forName("art.arcane.auram.origin.OriginNetwork$Action");
                var choose = origin.getDeclaredMethod("choose", ServerPlayer.class, action, ResourceLocation.class);
                choose.setAccessible(true);
                choose.invoke(null, actor, action.getField(begin == null ? "BEGIN" : "CONFIRM").get(null), ResourceLocation.parse("auram:kitchen_sink"));
                if (begin == null) HOLDS.put(actor, now);
                else HOLDS.remove(actor);
                return false;
            }
            var expire = Class.forName("art.arcane.auram.origin.OriginSpawnProtection")
                    .getDeclaredMethod("setExpiration", ServerPlayer.class, long.class);
            expire.setAccessible(true);
            expire.invoke(null, actor, 0L);
            actor.getInventory().clearContent();
            ((EnginePlayerProfile) profile).runtime().getData().giveMasterXp(10000);
        }
        actor.connection.teleport(position.x, position.y, position.z, actor.getYRot(), actor.getXRot());
        ARRIVED.put(actor, actor.server.getTickCount());
        return false;
    }

    public static void unbindCompass(ServerPlayer actor) {
        if (!ModList.get().isLoaded("worldedit")) return;
        var previous = actor.getMainHandItem();
        try {
            actor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COMPASS));
            int result = actor.server.getCommands().performPrefixedCommand(actor.createCommandSourceStack(), "tool none");
            LogUtils.getLogger().info("WorldEdit compass: /tool none result {} operator {}", result, actor.hasPermissions(2));
        } finally {
            actor.setItemInHand(InteractionHand.MAIN_HAND, previous);
        }
    }

    public static LearnResult locked(ServerPlayer actor, Id skill, Id power) {
        var profile = AuramAdapt.profile(actor);
        long before = profile.skill(skill).knowledge();
        int held = profile.power();
        var result = profile.learn(power, 1, LearnOptions.paying().quietly());
        if (result.status() != LearnResult.Status.CANCELLED || before != profile.skill(skill).knowledge()
                || held != profile.power() || profile.level(power) != 0) throw new AssertionError(power + " gate: " + result.status());
        return result;
    }

    public static void unlock(ServerPlayer actor, Id power, Runnable buy, IntSupplier rank, BooleanSupplier stock) {
        off(actor, power, stock.getAsBoolean());
        buy.run();
        boolean allowed = actor.getAbilities().mayBuild;
        try {
            actor.getAbilities().mayBuild = false;
            if (rank.getAsInt() != 0 || !stock.getAsBoolean()) throw new AssertionError("Active without permission: " + power);
        } finally {
            actor.getAbilities().mayBuild = allowed;
        }
        if (rank.getAsInt() != 1) throw new AssertionError("Permission not restored: " + power);
        LogUtils.getLogger().info("DENIED {} then restored", power);
        checkLearned(actor, power, rank, stock);
    }

    public static void checkLearned(ServerPlayer actor, Id power, IntSupplier rank, BooleanSupplier stock) {
        var profile = AuramAdapt.profile(actor);
        var skill = profile.skill(Id.parse(power.toString().split("/")[0]));
        long funds = skill.knowledge();
        int held = profile.power();
        var preferences = profile.preferences();
        try {
            preferences.set(power, CommonPreferences.ENABLED, Toggle.OFF);
            if (preferences.get(power, CommonPreferences.ENABLED) != Toggle.OFF || rank.getAsInt() != 0
                    || skill.adaptations().getOrDefault(power, 0) != 1 || !stock.getAsBoolean()) {
                throw new AssertionError("Disabled: " + power);
            }
        } finally {
            preferences.set(power, CommonPreferences.ENABLED, Toggle.ON);
        }
        if (rank.getAsInt() != 1 || skill.knowledge() != funds || held != profile.power()) {
            throw new AssertionError("Re-enabled: " + power);
        }
        LogUtils.getLogger().info("DISABLED {} then restored", power);
        try {
            skill.addKnowledge(-funds);
            var result = profile.learn(power, 2, LearnOptions.paying().quietly());
            if (result.status() != LearnResult.Status.INSUFFICIENT_KNOWLEDGE || skill.knowledge() != 0
                    || held != profile.power() || rank.getAsInt() != 1) throw new AssertionError(power + " unfunded: " + result.status());
        } finally {
            skill.addKnowledge(funds - skill.knowledge());
        }
        if (skill.knowledge() != funds) throw new AssertionError("Knowledge not restored: " + power);
        LogUtils.getLogger().info("UNFUNDED {} retained rank I", power);
    }

    public static boolean sneakUse(ServerPlayer actor, BlockPos pos, Direction face) {
        boolean sneak = actor.isShiftKeyDown();
        actor.setShiftKeyDown(true);
        try {
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false);
            var click = new PlayerInteractEvent.RightClickBlock(actor, InteractionHand.MAIN_HAND, pos, hit);
            boolean handled = MinecraftForge.EVENT_BUS.post(click);
            if (handled && !click.getCancellationResult().consumesAction()) {
                throw new AssertionError("Blocked control: " + actor.getMainHandItem() + " at " + pos + ": "
                        + click.getCancellationResult() + " " + click.getUseBlock() + "/" + click.getUseItem());
            }
            return handled;
        } finally {
            actor.setShiftKeyDown(sneak);
        }
    }

    public static void off(ServerPlayer actor, Id power, boolean unchanged) {
        if (!unchanged || AuramAdapt.profile(actor).level(power) != 0) throw new AssertionError("Off: " + power);
        LogUtils.getLogger().info("OFF {}", power);
    }

    public static void finish(String suite, Throwable error) {
        String name = TechPlaytest.class.getPackageName() + "." + suite + "Integration";
        String failure = error == null ? "" : "<failure>" + error.toString().replace("&", "&amp;")
                .replace("<", "&lt;").replace(">", "&gt;") + "</failure>";
        String xml = "<testsuite name=\"" + name + "\" tests=\"1\" failures=\"" + (error == null ? 0 : 1) + "\">"
                + "<testcase classname=\"" + name + "\" name=\"gameplay\">" + failure + "</testcase></testsuite>";
        try {
            Files.writeString(Path.of("TEST-" + name + ".xml"), xml);
            if (SUITES.contains(suite)) cooldown = 40;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
