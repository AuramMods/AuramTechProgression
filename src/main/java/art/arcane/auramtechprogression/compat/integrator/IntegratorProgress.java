package art.arcane.auramtechprogression.compat.integrator;

import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.player.PlayerSection;
import art.arcane.auram.books.CarriedGuideOpened;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;

import java.util.Map;
import java.util.Set;

public final class IntegratorProgress {
    public static final ResourceLocation SKILL = ResourceLocation.fromNamespaceAndPath("auram", "integrator");
    public static final ResourceLocation ICON = itemId("logic_programmer");
    private static final String HISTORY = "auram.integrator";
    private static final ResourceLocation GUIDE = itemId("on_the_dynamics_of_integration");
    private static final Set<String> MODULES = Set.of("integrateddynamics", "integratedcrafting", "integratedterminals");
    private static final Set<String> STARTERS = Set.of("squeezer", "drying_basin", "cable", "logic_programmer",
            "portable_logic_programmer", "part_redstone_reader", "part_inventory_reader", "mechanical_squeezer");
    private static final Map<String, String> NATIVE = Map.of(
            "card/constant", "logic_operations/constant_definition",
            "card/operator", "logic_operations/arithmetic_addition",
            "card/reader", "aspects/redstone_capturing",
            "part/display", "aspects/redstone_observement",
            "terminal/storage", "integratedterminals:storage_terminal/gui_storage_terminal");
    private static PlayerSection<Enrollment> enrollment;

    private IntegratorProgress() {}

    public static void install() {
        AuramSkills.register(SKILL.getPath(), "Integrator",
                "Process Menril, program logic, and connect readers, machines, and terminals.", ICON, 0x5BCED2);
        CarriedGuideOpened.listen(IntegratorProgress::isGuide, IntegratorProgress::discover);
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(IntegratorProgress::tick);
        bus.addListener(IntegratorProgress::held);
        bus.addListener(IntegratorProgress::crafted);
        bus.addListener(IntegratorNetwork::opened);
        bus.addListener(IntegratorNetwork::advanced);
        bus.addListener(EventPriority.LOWEST, IntegratorControls::tap);
        bus.addListener(IntegratorControls::tick);
        bus.addListener(FootSwitch::jump);
        bus.addListener(EventPriority.LOWEST, FootSwitch::fall);
        bus.addListener(VariableLens::logout);
        BatchPromise.install();
    }

    public static void register(ContentRegistrar registrar) {
        enrollment = registrar.playerSection("integrator_enrollment", Enrollment.class, Enrollment::new);
        IntegratorAdaptations.register(registrar);
    }

    public static ResourceLocation itemId(String path) {
        return path.indexOf(':') >= 0 ? ResourceLocation.tryParse(path) : ResourceLocation.tryBuild("integrateddynamics", path);
    }

    public static ResourceLocation itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem());
    }

    private static boolean isGuide(ItemStack stack) {
        return GUIDE.equals(itemId(stack));
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 20 != 0 || !GameplaySkillXp.eligible(player) || enrollment == null) return;
        var profile = AuramAdapt.profile(player);
        if (profile == null) return;
        var state = profile.section(enrollment);
        boolean returning = !state.checked && (NATIVE.values().stream().anyMatch(path -> advancement(player, path))
                || STARTERS.stream().map(IntegratorProgress::item).anyMatch(item -> everCrafted(player, item)));
        state.checked = true;
        if (returning || has(player, "discovery") || isGuide(player.getMainHandItem()) || isGuide(player.getOffhandItem())) {
            discover(player);
        }
    }

    private static void held(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSlot().getType() == EquipmentSlot.Type.HAND
                && isGuide(event.getTo())) discover(player);
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getCrafting().isEmpty()) return;
        ResourceLocation id = itemId(event.getCrafting());
        if (isGuide(event.getCrafting())) {
            discover(player);
        } else if (MODULES.contains(id.getNamespace()) && (has(player, "discovery")
                || (id.getNamespace().equals("integrateddynamics") && STARTERS.contains(id.getPath())))) {
            work(player, "made/" + id, 4, "fabrication", 1, 16);
        }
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
            GameplaySkillXp.first(player, SKILL, "discovery", "first_integration", 10);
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
