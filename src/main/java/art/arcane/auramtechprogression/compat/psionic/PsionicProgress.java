package art.arcane.auramtechprogression.compat.psionic;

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
import vazkii.psi.api.cad.EnumCADComponent;
import vazkii.psi.api.cad.ICAD;

import java.util.Set;

public final class PsionicProgress {
    public static final ResourceLocation SKILL = ResourceLocation.fromNamespaceAndPath("auram", "psionic");
    public static final ResourceLocation ICON = itemId("programmer");
    private static final String HISTORY = "auram.psionic";
    private static final String BOOK = "psi:encyclopaedia_psionica";
    private static final ResourceLocation PATCHOULI_BOOK = ResourceLocation.fromNamespaceAndPath("patchouli", "guide_book");
    private static final Set<String> STARTERS = Set.of("cad_assembler", "cad_assembly_iron", "programmer", "cad_core_basic",
            "cad_socket_basic", "spell_bullet", "spell_drive");
    private static final Set<String> NATIVE_STAGES = Set.of("fake_level_psidust", "main/psidust", "tutorial1", "tutorial2",
            "tutorial3", "tutorial4", "numbers_intro", "vectors_intro", "entities_intro", "projectiles", "block_works",
            "movement", "elemental_arts", "loopcasting", "infusion", "greater_infusion", "block_movement", "tool_casting", "positive_effects",
            "negative_effects", "exosuit_casting", "trigonometry", "smeltery", "flow_control", "block_conjuration",
            "eidos_reversal", "detection_dynamics", "memory_management", "secondary_operators", "list_operations");
    private static PlayerSection<Enrollment> enrollment;

    private PsionicProgress() {}

    public static void install() {
        AuramSkills.register(SKILL.getPath(), "Psionic",
                "Program spells, build CADs, and cast through tools, focal points, and exosuit sensors.", ICON, 0x6AD7CB);
        CarriedGuideOpened.listen(PsionicProgress::isGuide, PsionicProgress::discover);
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(PsionicProgress::tick);
        bus.addListener(PsionicProgress::held);
        bus.addListener(PsionicProgress::crafted);
        bus.addListener(PsionicAdaptations::cast);
        bus.addListener(PsionicAdaptations::regen);
        bus.addListener(PsionicSpells::loopEnded);
    }

    public static void register(ContentRegistrar registrar) {
        enrollment = registrar.playerSection("psionic_enrollment", Enrollment.class, Enrollment::new);
        PsionicAdaptations.register(registrar);
    }

    public static ResourceLocation itemId(String path) {
        return path.indexOf(':') >= 0 ? ResourceLocation.tryParse(path) : ResourceLocation.tryBuild("psi", path);
    }

    public static ResourceLocation itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem());
    }

    static boolean isGuide(ItemStack stack) {
        return PATCHOULI_BOOK.equals(itemId(stack)) && stack.hasTag()
                && BOOK.equals(stack.getTag().getString("patchouli:book"));
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 20 != 0 || !GameplaySkillXp.eligible(player) || enrollment == null) return;
        var profile = AuramAdapt.profile(player);
        if (profile == null) return;
        var state = profile.section(enrollment);
        boolean returning = !state.checked && (advancement(player, "fake_level_psidust")
                || STARTERS.stream().map(PsionicProgress::item).anyMatch(item -> everCrafted(player, item)));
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
        } else if (id.getNamespace().equals("psi") && (STARTERS.contains(id.getPath()) || has(player, "discovery"))) {
            work(player, "made/" + id, 4, "crafting", 1, 20);
        }
    }

    public static void assembled(Player actor, ItemStack result) {
        if (!(actor instanceof ServerPlayer player) || !(result.getItem() instanceof ICAD cad)) return;
        var assembly = cad.getComponentInSlot(result, EnumCADComponent.ASSEMBLY);
        if (assembly.isEmpty()) return;
        work(player, "cad/assembled", 12, "assembly", 2, 24);
        work(player, "cad/" + itemId(assembly).getPath(), 10, "assembly", 0, 0);
        if (!cad.getComponentInSlot(result, EnumCADComponent.CORE).isEmpty()
                && !cad.getComponentInSlot(result, EnumCADComponent.SOCKET).isEmpty()) {
            work(player, "cad/socketed", 10, "assembly", 0, 0);
        }
        if (!cad.getComponentInSlot(result, EnumCADComponent.BATTERY).isEmpty()) {
            work(player, "cad/battery", 8, "assembly", 0, 0);
        }
        if (!cad.getComponentInSlot(result, EnumCADComponent.DYE).isEmpty()) {
            work(player, "cad/colorizer", 5, "assembly", 0, 0);
        }
    }

    static void study(ServerPlayer player, String group) {
        String receipt = "stage/" + group;
        if (NATIVE_STAGES.contains(group) && !has(player, receipt)) {
            work(player, receipt, 4, "study", 0, 0);
        }
    }

    public static void reserveSpent(Player actor) {
        if (actor instanceof ServerPlayer player) work(player, "cad/reserve_used", 12, "reserve", 0, 0);
    }

    public static void converted(Player actor, ItemStack result) {
        if (!(actor instanceof ServerPlayer player)) return;
        if (isGuide(result)) {
            work(player, "material/guide", 7, "materials", 0, 0);
            return;
        }
        var id = itemId(result);
        if (!id.getNamespace().equals("psi")) return;
        work(player, "material/" + id.getPath(), switch (id.getPath()) {
            case "psidust" -> 10;
            case "psimetal", "cad_assembly_psimetal" -> 15;
            case "psigem", "ebony_substance", "ivory_substance" -> 20;
            default -> 8;
        }, "materials", 2, 32);
        if (id.getPath().equals("psidust")) study(player, "fake_level_psidust");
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
        if (key.startsWith("stage/")) {
            String stage = key.substring(6);
            return NATIVE_STAGES.contains(stage) && (has(player, key) || advancement(player, stage));
        }
        if (!key.startsWith("gear/")) return has(player, key);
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
            GameplaySkillXp.first(player, SKILL, "discovery", "first_focus", 10);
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
