package art.arcane.auramtechprogression.compat.nuclear;

import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.player.PlayerSection;
import art.arcane.auram.books.CarriedGuideOpened;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import art.arcane.auram.weather.WeatherNetwork;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.Level;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import java.util.Map;
import java.util.Set;

public final class NuclearProgress {
    public static final ResourceLocation SKILL = ResourceLocation.fromNamespaceAndPath("auram", "nuclear");
    public static final ResourceLocation ICON = itemId("geiger_counter");
    private static final String HISTORY = "auram.nuclear";
    private static final String PASSIVE_GUIDE_SLOT = "auram.nuclear.passive_guide_slot";
    private static final ResourceLocation PATCHOULI_BOOK = ResourceLocation.fromNamespaceAndPath("patchouli", "guide_book");
    public static final ResourceKey<Level> WASTELAND = ResourceKey.create(Registries.DIMENSION, itemId("wasteland"));
    private static final Set<String> STARTERS = Set.of("chassis", "manufactory", "multitool", "geiger_counter");
    private static final Map<String, String> NATIVE = Map.ofEntries(
            Map.entry("assembly/solid", "fission/solid_fission_reactor_assembled"),
            Map.entry("assembly/pebble", "fission/pebble_fission_reactor_assembled"),
            Map.entry("assembly/salt", "fission/salt_fission_reactor_assembled"),
            Map.entry("assembly/exchanger", "heat_exchanger/heat_exchanger_assembled"),
            Map.entry("assembly/condenser", "heat_exchanger/condenser_assembled"),
            Map.entry("assembly/turbine", "turbine/turbine_assembled"),
            Map.entry("assembly/pool", "large_machines/decay_pool_assembled"),
            Map.entry("assembly/distiller", "large_machines/distiller_assembled"),
            Map.entry("assembly/electrolyzer", "large_machines/electrolyzer_assembled"),
            Map.entry("assembly/infiltrator", "large_machines/infiltrator_assembled"));
    private static PlayerSection<Enrollment> enrollment;

    private NuclearProgress() {}

    public static void install() {
        AuramSkills.register(SKILL.getPath(), "Nuclear",
                "Run nuclear machinery, track fallout and treat radiation exposure.", ICON, 0xE6A05D);
        WeatherNetwork.installFalloutSurvey(player -> NuclearAdaptations.rank(player, NuclearAdaptations.Perk.SURVEY));
        FieldMedic.install();
        HotBrick.install();
        ReactorBlueprint.install();
        CleanRoom.install();
        SurveyLine.install();
        CarriedGuideOpened.listen(NuclearProgress::isGuide, NuclearProgress::discover);
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(NuclearProgress::tick);
        bus.addListener(NuclearProgress::held);
        bus.addListener(NuclearProgress::crafted);
        bus.addListener(NuclearProgress::useGuide);
        bus.addListener(NuclearProgress::advanced);
        bus.addListener(NuclearProgress::travel);
        bus.addListener(NuclearWorkshop::opened);
    }

    public static void register(ContentRegistrar registrar) {
        enrollment = registrar.playerSection("nuclear_enrollment", Enrollment.class, Enrollment::new);
        NuclearAdaptations.register(registrar);
    }

    public static ResourceLocation itemId(String path) {
        return path.indexOf(':') >= 0 ? ResourceLocation.tryParse(path) : ResourceLocation.tryBuild("nuclearcraft", path);
    }

    public static ResourceLocation itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem());
    }

    public static boolean isGuide(ItemStack stack) {
        return PATCHOULI_BOOK.equals(itemId(stack)) && stack.hasTag()
                && "nuclearcraft:guide".equals(stack.getTag().getString("patchouli:book"));
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 20 != 0) return;
        if (!GameplaySkillXp.eligible(player) || enrollment == null) return;
        if (player.level().dimension() == WASTELAND && !has(player, "field/wasteland")) visit(player);
        var profile = AuramAdapt.profile(player);
        if (profile == null) return;
        var state = profile.section(enrollment);
        boolean returning = !state.checked && (NATIVE.values().stream().anyMatch(path -> advancement(player, path))
                || STARTERS.stream().map(NuclearProgress::item).anyMatch(item -> everCrafted(player, item)));
        state.checked = true;
        var persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        boolean passiveGuide = isPassiveGuide(player);
        if (persisted.contains(PASSIVE_GUIDE_SLOT) && (!passiveGuide || !isGuide(player.getMainHandItem()))) {
            persisted.remove(PASSIVE_GUIDE_SLOT);
        }
        if (returning || has(player, "discovery") || !passiveGuide && isGuide(player.getMainHandItem())
                || isGuide(player.getOffhandItem())) discover(player);
    }

    private static void held(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSlot().getType() == EquipmentSlot.Type.HAND
                && isGuide(event.getTo()) && (event.getSlot() == EquipmentSlot.OFFHAND || !isPassiveGuide(player))) {
            discover(player);
        }
    }

    public static void issuedGuideToHand(ServerPlayer player) {
        if (!GameplaySkillXp.eligible(player) || has(player, "discovery")) return;
        var root = player.getPersistentData();
        var persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        persisted.putInt(PASSIVE_GUIDE_SLOT, player.getInventory().selected);
        root.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    private static boolean isPassiveGuide(ServerPlayer player) {
        var persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        return persisted.contains(PASSIVE_GUIDE_SLOT) && persisted.getInt(PASSIVE_GUIDE_SLOT) == player.getInventory().selected;
    }

    private static void useGuide(PlayerInteractEvent.RightClickItem event) {
        if (event.getEntity() instanceof ServerPlayer player && isGuide(event.getItemStack())) discover(player);
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getCrafting().isEmpty()) return;
        ResourceLocation id = itemId(event.getCrafting());
        if (isGuide(event.getCrafting())) {
            discover(player);
        } else if ("nuclearcraft".equals(id.getNamespace()) && (has(player, "discovery") || STARTERS.contains(id.getPath())
                || ReactorBlueprint.controller(event.getCrafting()))) {
            work(player, "made/" + id, 4, "fabrication", 1, 16);
        }
    }

    private static void advanced(AdvancementEvent.AdvancementEarnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var id = event.getAdvancement().getId();
        if (!id.getNamespace().equals("nuclearcraft")) return;
        NATIVE.forEach((proof, path) -> {
            if (id.getPath().equals(path)) work(player, proof, 18, "commissioning", 0, 0);
        });
    }

    private static void travel(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (event.getTo() == WASTELAND) visit(player);
    }

    private static void visit(ServerPlayer player) {
        work(player, "field/wasteland", 18, "wasteland", 0, 0);
    }

    public static void work(ServerPlayer player, String key, int first, String repeatGroup, int repeat, int limit) {
        if (!GameplaySkillXp.eligible(player)) return;
        discover(player);
        boolean known = has(player, key);
        remember(player, key);
        GameplaySkillXp.first(player, SKILL, key, key, first);
        if (known && repeat > 0) GameplaySkillXp.repeated(player, SKILL, repeatGroup, repeat, limit);
    }

    public static boolean has(ServerPlayer player, String key) {
        return player != null && player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG)
                .getCompound(HISTORY).getBoolean(key);
    }

    static boolean qualifies(ServerPlayer player, String key) {
        if (key.equals("assembly/blueprint")) return ReactorBlueprint.crafted(player);
        if (!key.startsWith("gear/")) {
            String criterion = NATIVE.get(key);
            return has(player, key) || (criterion != null && advancement(player, criterion));
        }
        var id = itemId(key.substring(5));
        var item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
        return item != Items.AIR && (everCrafted(player, item) || has(player, "made/" + id)
                || player.getStats().getValue(Stats.ITEM_PICKED_UP.get(item)) > 0
                || player.getOffhandItem().is(item) || player.getInventory().items.stream().anyMatch(stack -> stack.is(item))
                || player.getInventory().armor.stream().anyMatch(stack -> stack.is(item)));
    }

    private static boolean advancement(ServerPlayer player, String path) {
        var nativeStage = player.server.getAdvancements().getAdvancement(itemId(path));
        return nativeStage != null && player.getAdvancements().getOrStartProgress(nativeStage).isDone();
    }

    private static Item item(String path) {
        var id = itemId(path);
        return id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
    }

    private static boolean everCrafted(ServerPlayer player, Item item) {
        return item != Items.AIR && player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0;
    }

    private static void discover(ServerPlayer player) {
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
            GameplaySkillXp.first(player, SKILL, "discovery", "workshop_entry", 10);
            profile.requestSave();
        }
    }

    private static void remember(ServerPlayer player, String key) {
        CompoundTag root = player.getPersistentData();
        CompoundTag persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag progress = persisted.getCompound(HISTORY);
        if (progress.getBoolean(key)) return;
        progress.putBoolean(key, true);
        persisted.put(HISTORY, progress);
        root.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    private static final class Enrollment {
        private boolean enrolled;
        private transient boolean checked;
    }
}
