package art.arcane.auramtechprogression.compat.industrialforegoing.progression;

import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.player.PlayerSection;
import art.arcane.auram.books.CarriedGuideOpened;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import com.buuz135.industrial.block.generator.tile.MycelialGeneratorTile;
import com.buuz135.industrial.block.generator.tile.MycelialReactorTile;
import com.buuz135.industrial.block.tile.IndustrialWorkingTile;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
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
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class IndustrialistProgress {
    private static final String MOD = "industrialforegoing";
    private static final String MANUAL = MOD + ":industrial_foregoing";
    private static final String OWNER = "auram.industrialist.owner";
    private static final String RECEIPTS = "auram.industrialist";
    public static final ResourceLocation SKILL = ResourceLocation.fromNamespaceAndPath("auram", "industrialist");
    public static final ResourceLocation ICON = nativeId("dissolution_chamber");

    private static final Set<String> STARTERS = Set.of("machine_frame_pity", "fluid_extractor", "latex_processing_unit",
            "dissolution_chamber", "pitiful_generator");
    private static final Map<String, String> PROCESSING = Map.ofEntries(
            Map.entry("latex_processing_unit", "work/rubber"),
            Map.entry("material_stonework_factory", "work/stonework"),
            Map.entry("resourceful_furnace", "work/smelt"),
            Map.entry("sludge_refiner", "work/sludge"),
            Map.entry("sewage_composter", "work/compost"),
            Map.entry("washing_factory", "work/wash"),
            Map.entry("fermentation_station", "work/ferment"),
            Map.entry("fluid_sieving_machine", "work/sieve"),
            Map.entry("spores_recreator", "work/spores"),
            Map.entry("dye_mixer", "work/dye"),
            Map.entry("enchantment_factory", "work/enchant"),
            Map.entry("enchantment_applicator", "work/apply"),
            Map.entry("enchantment_extractor", "work/extract"),
            Map.entry("enchantment_sorter", "work/sort"));
    private static final Map<String, String> WORKING = Map.ofEntries(
            Map.entry("plant_sower", "farm/sow"),
            Map.entry("plant_gatherer", "farm/gather"),
            Map.entry("plant_fertilizer", "farm/fertilize"),
            Map.entry("animal_feeder", "farm/breed"),
            Map.entry("animal_baby_separator", "farm/separate"),
            Map.entry("animal_rancher", "farm/ranch"),
            Map.entry("block_breaker", "work/break"),
            Map.entry("fluid_placer", "work/place_fluid"),
            Map.entry("fluid_collector", "work/collect_fluid"));
    private static final Map<String, String> FRAMES = Map.of(
            "machine_frame_simple", "frame/simple", "machine_frame_advanced", "frame/advanced",
            "machine_frame_supreme", "frame/supreme");

    private static PlayerSection<Enrollment> enrollment;

    private IndustrialistProgress() {}

    private static ResourceLocation nativeId(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD, path);
    }

    public static void install() {
        AuramSkills.register(SKILL.getPath(), "Industrialist",
                "Build useful machines and keep a working Industrial Foregoing production line.",
                ICON, 0xF3B66E);
        CarriedGuideOpened.listen(IndustrialistProgress::manual, IndustrialistProgress::discover);
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(IndustrialistProgress::login);
        bus.addListener(IndustrialistProgress::tick);
        bus.addListener(IndustrialistProgress::held);
        bus.addListener(IndustrialistProgress::crafted);
        bus.addListener(EventPriority.LOWEST, IndustrialistProgress::placed);
        bus.addListener(EventPriority.LOWEST, IndustrialistProgress::commission);
        bus.addListener(EventPriority.LOWEST, FieldWorkshop::tap);
        bus.addListener(EventPriority.LOWEST, FloatingFarm::plant);
        bus.addListener(FieldRefinery::preserveCharge);
        bus.addListener(EventPriority.LOWEST, HouseCall::placed);
        bus.addListener(EventPriority.LOWEST, TunnelStride::breakBlock);
        bus.addListener(FieldWorkshop::tick);
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> FieldWorkshop.clear(event.getEntity()));
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> FieldWorkshop.clear(event.getEntity()));
        bus.addListener((PlayerEvent.Clone event) -> FieldWorkshop.clear(event.getOriginal()));
    }

    public static void register(ContentRegistrar registrar) {
        enrollment = registrar.playerSection("industrialist_enrollment", Enrollment.class, Enrollment::new);
        IndustrialistAdaptations.register(registrar);
    }

    public static boolean manual(ItemStack stack) {
        return stack.hasTag() && BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(
                ResourceLocation.fromNamespaceAndPath("patchouli", "guide_book"))
                && MANUAL.equals(stack.getTag().getString("patchouli:book"));
    }

    private static void held(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSlot().getType() == EquipmentSlot.Type.HAND
                && manual(event.getTo())) discover(player);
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
        if (has(player, "discovery") || manual(player.getMainHandItem()) || manual(player.getOffhandItem())) {
            discover(player);
            return;
        }
        for (String path : STARTERS) {
            Item item = BuiltInRegistries.ITEM.get(nativeId(path));
            if (item != Items.AIR && hardware(player, path, item)) {
                discover(player);
                return;
            }
        }
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        String path = nativePath(BuiltInRegistries.ITEM.getKey(event.getCrafting().getItem()));
        if (STARTERS.contains(path) || manual(event.getCrafting())) discover(player);
        if (!path.isEmpty() && has(player, "discovery")) record(player, "made/" + path, 5, "hardware", 1, 22);
    }

    private static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        String path = nativePath(BuiltInRegistries.BLOCK.getKey(event.getPlacedBlock().getBlock()));
        if (path.isEmpty()) return;
        BlockEntity tile = event.getLevel().getBlockEntity(event.getPos());
        if (tile != null) assignOwner(tile, player);
        if (STARTERS.contains(path)) discover(player);
        if (has(player, "discovery")) remember(player, "installed/" + path);
    }

    private static void commission(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)
                || event.getHand() != InteractionHand.MAIN_HAND || !player.isShiftKeyDown()
                || !manual(player.getOffhandItem()) || event.getUseBlock() == Event.Result.DENY
                || !event.getLevel().mayInteract(player, event.getPos())) return;
        BlockEntity tile = event.getLevel().getBlockEntity(event.getPos());
        if (tile == null || tilePath(tile).isEmpty() || ownerId(tile) != null) return;
        assignOwner(tile, player);
        discover(player);
        player.displayClientMessage(Component.translatable("auram.industrialist.commissioned"), true);
    }

    private static void assignOwner(BlockEntity tile, ServerPlayer player) {
        tile.getPersistentData().putUUID(OWNER, player.getUUID());
        tile.setChanged();
    }

    private static UUID ownerId(BlockEntity tile) {
        String nativeOwner = tile instanceof MycelialReactorTile reactor ? reactor.getOwner()
                : tile instanceof MycelialGeneratorTile generator ? generator.getOwner() : null;
        if (nativeOwner != null && !nativeOwner.isEmpty()) {
            try {
                return UUID.fromString(nativeOwner);
            } catch (IllegalArgumentException ignored) {
                // Older data can come from a non-player placement.
            }
        }
        CompoundTag data = tile.getPersistentData();
        return data.hasUUID(OWNER) ? data.getUUID(OWNER) : null;
    }

    public static ServerPlayer owner(BlockEntity tile) {
        if (!(tile.getLevel() instanceof ServerLevel level)) return null;
        UUID id = ownerId(tile);
        if (id == null) return null;
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
        return player != null && GameplaySkillXp.eligible(player) ? player : null;
    }

    private static String tilePath(BlockEntity tile) {
        return nativePath(BuiltInRegistries.BLOCK.getKey(tile.getBlockState().getBlock()));
    }

    private static String nativePath(ResourceLocation id) {
        return MOD.equals(id.getNamespace()) ? id.getPath() : "";
    }

    public static void processed(BlockEntity tile) {
        String key = PROCESSING.get(tilePath(tile));
        if (key != null) work(tile, key, 14, 2, 30);
    }

    public static void working(IndustrialWorkingTile<?> tile, IndustrialWorkingTile<?>.WorkAction result) {
        if (result.getEnergyConsumed() <= 0) return;
        String key = WORKING.get(tilePath(tile));
        if (key == null) return;
        // A slow Sower scan pays a small idle charge, unlike a completed planting.
        if (key.equals("farm/sow") && result.getWorkAmount() != 0.2f) return;
        work(tile, key, 14, 2, 32);
    }

    public static void dissolved(BlockEntity tile, ItemStack stack) {
        ServerPlayer player = owner(tile);
        if (player == null) return;
        String output = nativePath(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        record(player, "work/dissolve", 16, "work/dissolve", 3, 42);
        String frame = FRAMES.get(output);
        if (frame != null) record(player, frame, frame.equals("frame/supreme") ? 28 : 22, frame, 0, 0);
        if (!output.isEmpty()) remember(player, "made/" + output);
    }

    public static void work(BlockEntity tile, String key, int first, int each, int limit) {
        ServerPlayer player = owner(tile);
        if (player != null) record(player, key, first, key, each, limit);
    }

    public static void tool(Player user, String key, int first) {
        if (!(user instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        record(player, key, first, key, 2, 32);
    }

    static boolean qualifies(ServerPlayer player, String key) {
        if (!key.startsWith("hardware/")) return has(player, key);
        String path = key.substring("hardware/".length());
        ResourceLocation id = ResourceLocation.tryBuild(MOD, path);
        Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
        return item != Items.AIR && hardware(player, path, item);
    }

    private static boolean hardware(ServerPlayer player, String path, Item item) {
        return has(player, "made/" + path) || has(player, "installed/" + path)
                || player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0 || player.getOffhandItem().is(item)
                || player.getInventory().items.stream().anyMatch(stack -> stack.is(item));
    }

    private static void discover(ServerPlayer player) {
        if (enrollment == null || !GameplaySkillXp.eligible(player)) return;
        remember(player, "discovery");
        var profile = AuramAdapt.profile(player);
        if (profile == null) return;
        var state = profile.section(enrollment);
        if (state.enrolled) return;
        var change = AuramSkills.assign(player, SKILL);
        if (change == AuramSkills.Change.CHANGED || change == AuramSkills.Change.UNCHANGED) {
            state.enrolled = true;
            GameplaySkillXp.first(player, SKILL, "discovery", "manual", 13);
            profile.requestSave();
        }
    }

    private static void record(ServerPlayer player, String key, int first, String activity, int each, int limit) {
        if (!has(player, "discovery")) discover(player);
        if (!has(player, key)) remember(player, key);
        GameplaySkillXp.first(player, SKILL, "milestone", key, first);
        if (each > 0) GameplaySkillXp.repeated(player, SKILL, activity, each, limit);
    }

    public static boolean has(ServerPlayer player, String key) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(RECEIPTS).getBoolean(key);
    }

    private static void remember(ServerPlayer player, String key) {
        CompoundTag root = player.getPersistentData();
        CompoundTag persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag progress = persisted.getCompound(RECEIPTS);
        progress.putBoolean(key, true);
        persisted.put(RECEIPTS, progress);
        root.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    private static final class Enrollment {
        private boolean enrolled;
    }
}
