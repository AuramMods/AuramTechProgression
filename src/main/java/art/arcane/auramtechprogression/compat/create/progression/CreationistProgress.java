package art.arcane.auramtechprogression.compat.create.progression;

import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.player.PlayerSection;
import art.arcane.auram.books.CarriedGuideOpened;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

public final class CreationistProgress {
    private static final String MOD = "create";
    private static final String OWNER = "auram.creationist.owner";
    private static final String RECEIPTS = "auram.creationist";
    public static final ResourceLocation SKILL = ResourceLocation.fromNamespaceAndPath("auram", "creationist");
    private static final ResourceLocation GUIDE = ResourceLocation.fromNamespaceAndPath("auram", "create_inspiration_book");
    public static final ResourceLocation ICON = nativeId("wrench");

    private static final Set<String> STARTERS =
            Set.of("wrench", "hand_crank", "water_wheel", "mechanical_press", "millstone");
    private static final Map<String, Integer> NATIVE_WORK = Map.ofEntries(
            Map.entry("andesite_casing", 12), Map.entry("brass_casing", 16), Map.entry("copper_casing", 14),
            Map.entry("water_wheel", 14), Map.entry("windmill", 18), Map.entry("windmill_maxed", 20),
            Map.entry("shifting_gears", 14), Map.entry("speed_controller", 16), Map.entry("stressometer", 12),
            Map.entry("steam_engine", 20), Map.entry("steam_engine_maxed", 24), Map.entry("steam_whistle", 14),
            Map.entry("belt", 12), Map.entry("funnel", 13), Map.entry("chute", 13), Map.entry("mechanical_arm", 17),
            Map.entry("arm_blaze_burner", 18), Map.entry("linked_controller", 14), Map.entry("display_link", 15),
            Map.entry("display_board_0", 16), Map.entry("encased_fan", 12), Map.entry("deployer", 14),
            Map.entry("glass_pipe", 12), Map.entry("water_supply", 14), Map.entry("hose_pulley", 16),
            Map.entry("drain", 14), Map.entry("foods", 17),
            Map.entry("backtank", 14), Map.entry("diving_suit", 14), Map.entry("diving_suit_lava", 18),
            Map.entry("cardboard_armor", 14), Map.entry("extendo_grip", 14),
            Map.entry("super_glue", 14), Map.entry("contraption_actors", 18), Map.entry("clockwork_bearing", 16),
            Map.entry("portable_storage_interface", 19), Map.entry("self_deploying", 20),
            Map.entry("train_casing_00", 16), Map.entry("train", 23), Map.entry("track_signal", 14),
            Map.entry("conductor", 16), Map.entry("train_portal", 21), Map.entry("train_whistle", 14),
            Map.entry("table_cloth_shop", 16), Map.entry("frogport", 16));

    private static final Map<String, String> ACTIVATED_DRIVES = Map.ofEntries(
            Map.entry("large_water_wheel", "power/large_wheel"), Map.entry("clutch", "power/clutch"),
            Map.entry("gearshift", "power/gearshift"), Map.entry("encased_chain_drive", "power/chain_drive"),
            Map.entry("chain_conveyor", "freight/conveyor"), Map.entry("mechanical_pump", "fluid/pump"));
    private static PlayerSection<Enrollment> enrollment;
    private static final ThreadLocal<Dispatch> ACTIVE_DISPATCH = new ThreadLocal<>();

    private CreationistProgress() {}

    private static ResourceLocation nativeId(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD, path);
    }

    public static void install() {
        AuramSkills.register(SKILL.getPath(), "Creationist",
                "Build rotary machines, moving contraptions, working railways, and factories that serve each other.",
                ICON, 0xDEAC63);
        CarriedGuideOpened.listen(stack -> GUIDE.equals(BuiltInRegistries.ITEM.getKey(stack.getItem())), CreationistProgress::discover);
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(CreationistProgress::login);
        bus.addListener(CreationistProgress::tick);
        bus.addListener(CreationistProgress::held);
        bus.addListener(CreationistProgress::crafted);
        bus.addListener(CreationistProgress::nativeAdvance);
        bus.addListener(EventPriority.LOWEST, CreationistProgress::placed);
        bus.addListener(EventPriority.LOWEST, CreationistProgress::commission);
        bus.addListener(EventPriority.LOWEST, Railhead::select);
        bus.addListener(EventPriority.HIGH, CreationistControls::wind);
        bus.addListener(EventPriority.LOWEST, CreationistControls::use);
        bus.addListener(EventPriority.LOWEST, BacktankBrake::use);
        bus.addListener(Kickstart::tick);
    }

    public static void register(ContentRegistrar registrar) {
        enrollment = registrar.playerSection("creationist_enrollment", Enrollment.class, Enrollment::new);
        CreationistAdaptations.register(registrar);
    }

    private static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) reconcile(player);
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player
                && player.tickCount % 40 == 0) reconcile(player);
    }

    private static void reconcile(ServerPlayer player) {
        if (enrollment == null || !GameplaySkillXp.eligible(player)) return;
        var profile = AuramAdapt.profile(player);
        if (profile == null || profile.section(enrollment).enrolled) return;
        if (has(player, "discovery") || starter(player.getOffhandItem())
                || player.getInventory().items.stream().anyMatch(CreationistProgress::starter)) {
            discover(player);
            reconcileNative(player);
            return;
        }
        for (String path : STARTERS) {
            Item item = BuiltInRegistries.ITEM.get(nativeId(path));
            if (player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0) {
                discover(player);
                reconcileNative(player);
                return;
            }
        }
        for (String path : NATIVE_WORK.keySet()) {
            if (nativeDone(player, path)) {
                discover(player);
                reconcileNative(player);
                return;
            }
        }
    }

    private static void reconcileNative(ServerPlayer player) {
        for (var entry : NATIVE_WORK.entrySet()) {
            String path = entry.getKey();
            if (nativeDone(player, path)) record(player, "native/" + path, entry.getValue(), 0, 0);
        }
    }

    private static boolean nativeDone(ServerPlayer player, String path) {
        var advancement = player.server.getAdvancements().getAdvancement(nativeId(path));
        return advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    private static boolean starter(ItemStack stack) {
        return STARTERS.contains(nativePath(BuiltInRegistries.ITEM.getKey(stack.getItem())));
    }

    private static void held(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSlot().getType() == EquipmentSlot.Type.HAND
                && starter(event.getTo())) discover(player);
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        String path = nativePath(BuiltInRegistries.ITEM.getKey(event.getCrafting().getItem()));
        if (STARTERS.contains(path)) discover(player);
        if (!path.isEmpty() && has(player, "discovery")) record(player, "made/" + path, 5, 0, 0);
    }

    private static void nativeAdvance(AdvancementEvent.AdvancementEarnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        String path = nativePath(event.getAdvancement().getId());
        Integer reward = NATIVE_WORK.get(path);
        if (reward != null) record(player, "native/" + path, reward, 0, 0);
    }

    private static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        String path = nativePath(BuiltInRegistries.BLOCK.getKey(event.getPlacedBlock().getBlock()));
        if (path.isEmpty()) return;
        BlockEntity tile = event.getLevel().getBlockEntity(event.getPos());
        if (tile instanceof SmartBlockEntity && !tile.getPersistentData().hasUUID(OWNER)) assignOwner(tile, player);
        if (STARTERS.contains(path)) discover(player);
        if (has(player, "discovery")) remember(player, "installed/" + path);
    }

    private static void commission(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)
                || event.getHand() != InteractionHand.MAIN_HAND || !player.isShiftKeyDown()
                || !event.getItemStack().isEmpty() || !BuiltInRegistries.ITEM.getKey(player.getOffhandItem().getItem()).equals(ICON)
                || event.getUseBlock() == Event.Result.DENY || event.getUseItem() == Event.Result.DENY
                || !player.canReach(event.getPos(), 0) || !Railhead.permitted(player, event.getPos(), false)) return;
        BlockEntity tile = event.getLevel().getBlockEntity(event.getPos());
        if (!(tile instanceof SmartBlockEntity) || blockPath(tile).isEmpty() || tile.getPersistentData().hasUUID(OWNER)) return;
        assignOwner(tile, player);
        discover(player);
        player.displayClientMessage(Component.translatable("auram.creationist.commissioned"), true);
    }

    private static void assignOwner(BlockEntity tile, ServerPlayer player) {
        tile.getPersistentData().putUUID(OWNER, player.getUUID());
        tile.setChanged();
        if (tile instanceof KineticBlockEntity drive && drive.getSpeed() != 0) driveActivated(drive);
    }

    public static ServerPlayer owner(BlockEntity tile) {
        if (!(tile.getLevel() instanceof ServerLevel level)) return null;
        CompoundTag data = tile.getPersistentData();
        return data.hasUUID(OWNER) ? owner(level.getServer(), data.getUUID(OWNER)) : null;
    }

    public static ServerPlayer owner(MinecraftServer server, UUID owner) {
        if (owner == null || server == null || !server.isSameThread()) return null;
        ServerPlayer player = server.getPlayerList().getPlayer(owner);
        return GameplaySkillXp.eligible(player) ? player : null;
    }

    private static String nativePath(ResourceLocation id) {
        return MOD.equals(id.getNamespace()) ? id.getPath() : "";
    }

    public static String blockPath(BlockEntity tile) {
        return nativePath(BuiltInRegistries.BLOCK.getKey(tile.getBlockState().getBlock()));
    }

    public static void driveActivated(BlockEntity tile) {
        String proof = ACTIVATED_DRIVES.get(blockPath(tile));
        if (proof != null) work(tile, proof, 14, 0, 0);
    }

    public static void work(BlockEntity tile, String key, int first, int repeat, int limit) {
        work(owner(tile), key, first, repeat, limit);
    }

    public static void work(ServerPlayer player, String key, int first, int repeat, int limit) {
        if (GameplaySkillXp.eligible(player)) record(player, key, first, repeat, limit);
    }

    public static <T> T dispatch(ServerPlayer requester, String proof, Supplier<T> operation) {
        if (!GameplaySkillXp.eligible(requester)) return operation.get();
        Dispatch previous = ACTIVE_DISPATCH.get();
        var dispatch = new Dispatch(requester, proof);
        ACTIVE_DISPATCH.set(dispatch);
        try {
            return operation.get();
        } finally {
            if (previous == null) ACTIVE_DISPATCH.remove();
            else ACTIVE_DISPATCH.set(previous);
            if (dispatch.packed) record(dispatch.requester, dispatch.proof, 21, 3, 36);
        }
    }

    public static void packaged(BlockEntity tile, boolean addressed) {
        work(tile, "freight/pack", 17, 2, 36);
        if (addressed) work(tile, "freight/address", 16, 0, 0);
        Dispatch active = ACTIVE_DISPATCH.get();
        if (active != null && tile.getLevel() instanceof ServerLevel level && level.getServer() == active.requester.server) {
            active.packed = true;
        }
    }

    static boolean qualifies(ServerPlayer player, String key) {
        if (key.startsWith("native/")) return has(player, key) || nativeDone(player, key.substring(7));
        if (!key.startsWith("hardware/")) return has(player, key);
        String path = key.substring(9);
        ResourceLocation id = ResourceLocation.tryBuild(MOD, path);
        Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
        return item != Items.AIR && (has(player, "made/" + path) || has(player, "installed/" + path)
                || player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0 || player.getOffhandItem().is(item)
                || player.getInventory().items.stream().anyMatch(stack -> stack.is(item)));
    }

    public static void discover(ServerPlayer player) {
        if (!GameplaySkillXp.eligible(player)) return;
        remember(player, "discovery");
        if (enrollment == null) return;
        var profile = AuramAdapt.profile(player);
        if (profile == null) return;
        var state = profile.section(enrollment);
        if (state.enrolled) return;
        var change = AuramSkills.assign(player, SKILL);
        if (change == AuramSkills.Change.CHANGED || change == AuramSkills.Change.UNCHANGED) {
            state.enrolled = true;
            GameplaySkillXp.first(player, SKILL, "discovery", "workshop", 13);
            profile.requestSave();
        }
    }

    private static void record(ServerPlayer player, String key, int first, int repeat, int limit) {
        if (!has(player, "discovery")) discover(player);
        remember(player, key);
        GameplaySkillXp.first(player, SKILL, "milestone", key, first);
        if (repeat > 0) GameplaySkillXp.repeated(player, SKILL, key, repeat, limit);
    }

    public static boolean has(ServerPlayer player, String key) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(RECEIPTS).getBoolean(key);
    }

    private static void remember(ServerPlayer player, String key) {
        CompoundTag root = player.getPersistentData();
        CompoundTag persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag progress = persisted.getCompound(RECEIPTS);
        if (progress.getBoolean(key)) return;
        progress.putBoolean(key, true);
        persisted.put(RECEIPTS, progress);
        root.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    private static final class Enrollment {
        private boolean enrolled;
    }

    private static final class Dispatch {
        private final ServerPlayer requester;
        private final String proof;
        private boolean packed;

        private Dispatch(ServerPlayer requester, String proof) {
            this.requester = requester;
            this.proof = proof;
        }
    }
}
