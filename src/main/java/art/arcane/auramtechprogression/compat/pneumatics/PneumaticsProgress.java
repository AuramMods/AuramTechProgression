package art.arcane.auramtechprogression.compat.pneumatics;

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
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

import java.util.Map;
import java.util.Set;

public final class PneumaticsProgress {
    public static final ResourceLocation SKILL = ResourceLocation.fromNamespaceAndPath("auram", "pneumatics");
    public static final ResourceLocation ICON = itemId("pressure_gauge");
    private static final String HISTORY = "auram.pneumatics";
    private static final ResourceLocation PATCHOULI_BOOK = ResourceLocation.fromNamespaceAndPath("patchouli", "guide_book");
    private static final Set<String> MODULES = Set.of("pneumaticcraft", "appliedpneumatics");
    private static final Set<String> STARTERS = Set.of("pressure_tube", "air_compressor", "manual_compressor", "manometer");
    private static final Map<String, String> NATIVE = Map.of(
            "air/chamber_formed", "pressure_chamber",
            "air/charged_wrench", "pneumatic_wrench_charged",
            "armor/lift", "flight");
    private static PlayerSection<Enrollment> enrollment;

    private PneumaticsProgress() {}

    public static void install() {
        CompressedVent.install();
        PressurePrint.install();
        BuddyHose.install();
        AirChisel.install();
        JetTurn.install();
        RescueDrone.install();
        AuramSkills.register(SKILL.getPath(), "Pneumatics",
                "Control air, heat, electronics, tools, and automated PneumaticCraft work.", ICON, 0xE6A05D);
        CarriedGuideOpened.listen(PneumaticsProgress::isGuide, PneumaticsProgress::discover);
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(PneumaticsProgress::tick);
        bus.addListener(PneumaticsProgress::held);
        bus.addListener(PneumaticsProgress::crafted);
        bus.addListener(PneumaticsProgress::advanced);
        bus.addListener(PneumaticsWorkshop::tossed);
    }

    public static void register(ContentRegistrar registrar) {
        enrollment = registrar.playerSection("pneumatics_enrollment", Enrollment.class, Enrollment::new);
        PneumaticsAdaptations.register(registrar);
    }

    public static ResourceLocation itemId(String path) {
        return path.indexOf(':') >= 0 ? ResourceLocation.tryParse(path) : ResourceLocation.tryBuild("pneumaticcraft", path);
    }

    public static ResourceLocation itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem());
    }

    private static boolean isGuide(ItemStack stack) {
        return PATCHOULI_BOOK.equals(itemId(stack)) && stack.hasTag()
                && "pneumaticcraft:book".equals(stack.getTag().getString("patchouli:book"));
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 20 != 0 || !GameplaySkillXp.eligible(player) || enrollment == null) return;
        var profile = AuramAdapt.profile(player);
        if (profile == null) return;
        var state = profile.section(enrollment);
        boolean returning = !state.checked && (NATIVE.values().stream().anyMatch(path -> advancement(player, path))
                || STARTERS.stream().map(PneumaticsProgress::item).anyMatch(item -> everCrafted(player, item)));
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
                || (id.getNamespace().equals("pneumaticcraft") && STARTERS.contains(id.getPath())))) {
            work(player, "made/" + id, 4, "fabrication", 1, 16);
        }
    }

    private static void advanced(AdvancementEvent.AdvancementEarnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var id = event.getAdvancement().getId();
        if (!id.getNamespace().equals("pneumaticcraft")) return;
        NATIVE.forEach((proof, path) -> {
            if (id.getPath().equals(path)) work(player, proof, 13, "fieldwork", 0, 0);
        });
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
            GameplaySkillXp.first(player, SKILL, "discovery", "first_pressure", 10);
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
