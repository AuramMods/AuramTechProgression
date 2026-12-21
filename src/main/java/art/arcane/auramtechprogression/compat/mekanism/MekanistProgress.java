package art.arcane.auramtechprogression.compat.mekanism;

import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.player.PlayerSection;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import mekanism.api.recipes.MekanismRecipe;
import mekanism.api.recipes.MetallurgicInfuserRecipe;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tags.MekanismTags;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

import java.util.Set;

public final class MekanistProgress {
    public static final ResourceLocation SKILL = ResourceLocation.fromNamespaceAndPath("auram", "mekanist");
    public static final ResourceLocation ICON = id("configurator");
    private static final String DATA = "auram.mekanist";
    private static final Set<String> STARTERS = Set.of("metallurgic_infuser", "enrichment_chamber", "basic_energy_cube",
            "electrolytic_separator", "steel_casing", "digital_miner", "chemical_crystallizer");
    private static final Set<String> ADVANCEMENTS = Set.of("metallurgic_infuser", "steel_casing", "energy_cube",
            "enricher", "digital_miner", "chemical_crystallizer");
    private static final Set<String> FABRICATION = Set.of("configurator", "network_reader", "logistical_sorter",
            "atomic_disassembler", "quantum_entangloporter", "qio_drive_array", "modification_station",
            "basic_induction_cell", "sps_casing", "portable_qio_dashboard");
    private static final ResourceLocation CARBON = id("processing/iron/enriched");
    private static final ResourceLocation STEEL = id("processing/steel/enriched_iron_to_dust");
    private static final ResourceLocation ANTIMATTER = id("processing/lategame/antimatter_pellet/from_gas");
    private static PlayerSection<Enrollment> enrollment;

    private MekanistProgress() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("mekanism", path);
    }

    public static void install() {
        AuramSkills.register(SKILL.getPath(), "Mekanist", "Commission powered machines, separate chemicals, and build an industrial works.",
                ICON, 0xCEED67);
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(MekanistProgress::onEquipment);
        bus.addListener(MekanistProgress::onCraft);
        bus.addListener(MekanistProgress::onAdvancement);
        bus.addListener(MekanistProgress::onLogin);
        bus.addListener(MekanistProgress::onTick);
        bus.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, MekanistTools::tap);
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> MekanistTools.clear(event.getEntity()));
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> MekanistTools.clear(event.getEntity()));
        bus.addListener((PlayerEvent.Clone event) -> MekanistTools.clear(event.getOriginal()));
    }

    public static void register(ContentRegistrar registrar) {
        enrollment = registrar.playerSection("mekanist_enrollment", Enrollment.class, Enrollment::new);
        MekanistAdaptations.register(registrar);
    }

    private static boolean configurator(ItemStack stack) {
        return ICON.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    private static boolean workshop(ItemStack stack) {
        var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key.getNamespace().equals("mekanism") && STARTERS.contains(key.getPath());
    }

    private static void onEquipment(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSlot().getType() == EquipmentSlot.Type.HAND
                && !has(player, "discovery") && configurator(event.getTo())) discover(player);
    }

    private static void onCraft(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        var stack = event.getCrafting();
        var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (workshop(stack) || ("mekanism".equals(key.getNamespace()) && FABRICATION.contains(key.getPath()))) {
            receipt(player, "built/" + key.getPath(), "fabrication", 10);
        }
    }

    private static void onAdvancement(AdvancementEvent.AdvancementEarnEvent event) {
        var key = event.getAdvancement().getId();
        if (event.getEntity() instanceof ServerPlayer player && "mekanism".equals(key.getNamespace())
                && ADVANCEMENTS.contains(key.getPath())) discover(player);
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) reconcile(player);
    }

    private static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player
                && player.tickCount % 40 == 0) reconcile(player);
    }

    private static void reconcile(ServerPlayer player) {
        if (!GameplaySkillXp.eligible(player) || enrollment == null) return;
        var profile = AuramAdapt.profile(player);
        if (profile == null || profile.section(enrollment).processed) return;
        if (has(player, "discovery") || configurator(player.getOffhandItem())
                || workshop(player.getOffhandItem())
                || player.getInventory().items.stream().anyMatch(stack -> configurator(stack) || workshop(stack))) {
            discover(player);
            return;
        }
        if (profile.section(enrollment).checkedAdvancements) return;
        profile.section(enrollment).checkedAdvancements = true;
        for (String key : ADVANCEMENTS) {
            var advancement = player.server.getAdvancements().getAdvancement(id(key));
            if (advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone()) {
                discover(player);
                return;
            }
        }
    }

    public static void discover(ServerPlayer player) {
        if (!GameplaySkillXp.eligible(player)) return;
        remember(player, "discovery");
        if (enrollment == null) return;
        var profile = AuramAdapt.profile(player);
        if (profile == null) return;
        var state = profile.section(enrollment);
        if (state.processed) return;
        var now = AuramSkills.assign(player, SKILL);
        if (now == AuramSkills.Change.CHANGED || now == AuramSkills.Change.UNCHANGED) {
            state.processed = true;
            profile.requestSave();
            GameplaySkillXp.first(player, SKILL, "discovery", "commissioning", 15);
        }
    }

    public static ServerPlayer owner(TileEntityMekanism tile) {
        if (tile.getLevel() instanceof ServerLevel level && tile.hasSecurity()) {
            var id = tile.getSecurity().getOwnerUUID();
            if (id != null) return level.getServer().getPlayerList().getPlayer(id);
        }
        return null;
    }

    public enum Machine {
        INFUSER("infuse", 15), ENRICHER("enrich", 12), SEPARATOR("separate", 14),
        PURIFIER("purify", 16), INJECTOR("inject", 17), DISSOLVER("dissolve", 18),
        WASHER("wash", 15), CRYSTALLIZER("crystallize", 18), SMELTER("smelt", 12),
        PRESS("reaction", 16), CENTRIFUGE("centrifuge", 18), ACTIVATOR("activate", 18),
        SYNTHESIZER("synthesize", 24);

        private final String id;
        private final int xp;

        Machine(String id, int xp) {
            this.id = id;
            this.xp = xp;
        }

        public static Machine of(TileEntityMekanism tile) {
            var block = BuiltInRegistries.BLOCK.getKey(tile.getBlockState().getBlock());
            if (!"mekanism".equals(block.getNamespace())) return null;
            return switch (block.getPath()) {
                case "metallurgic_infuser", "basic_infusing_factory", "advanced_infusing_factory", "elite_infusing_factory",
                        "ultimate_infusing_factory" -> INFUSER;
                case "enrichment_chamber", "basic_enriching_factory", "advanced_enriching_factory", "elite_enriching_factory",
                        "ultimate_enriching_factory" -> ENRICHER;
                case "electrolytic_separator" -> SEPARATOR;
                case "purification_chamber", "basic_purifying_factory", "advanced_purifying_factory", "elite_purifying_factory",
                        "ultimate_purifying_factory" -> PURIFIER;
                case "chemical_injection_chamber", "basic_injecting_factory", "advanced_injecting_factory", "elite_injecting_factory",
                        "ultimate_injecting_factory" -> INJECTOR;
                case "chemical_dissolution_chamber" -> DISSOLVER;
                case "chemical_washer" -> WASHER;
                case "chemical_crystallizer" -> CRYSTALLIZER;
                case "energized_smelter", "basic_smelting_factory", "advanced_smelting_factory", "elite_smelting_factory",
                        "ultimate_smelting_factory" -> SMELTER;
                case "pressurized_reaction_chamber" -> PRESS;
                case "isotopic_centrifuge" -> CENTRIFUGE;
                case "solar_neutron_activator" -> ACTIVATOR;
                case "antiprotonic_nucleosynthesizer" -> SYNTHESIZER;
                default -> null;
            };
        }
    }

    private static boolean metal(ItemStack input) {
        return input.is(Tags.Items.INGOTS) || input.is(MekanismTags.Items.ALLOYS)
                || input.is(MekanismItems.ENRICHED_IRON.get()) || input.is(Items.NETHERITE_SCRAP)
                || input.is(ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "dusts/copper")));
    }

    public static void completed(TileEntityMekanism tile, Machine machine, MekanismRecipe work) {
        var player = owner(tile);
        if (!GameplaySkillXp.eligible(player)) return;
        if (work instanceof MetallurgicInfuserRecipe infusion && !has(player, "work/infuse_metal")) {
            var inputs = infusion.getItemInput().getRepresentations();
            if (!inputs.isEmpty() && inputs.stream().allMatch(MekanistProgress::metal)) remember(player, "work/infuse_metal");
        }
        var recipe = work.getId();
        receipt(player, "work/" + machine.id, machine.id, machine.xp);
        if (CARBON.equals(recipe)) receipt(player, "work/carbon", "carbon", 12);
        if (STEEL.equals(recipe)) receipt(player, "work/steel", "steel", 18);
        if (ANTIMATTER.equals(recipe)) receipt(player, "work/antimatter", "antimatter", 45);
        GameplaySkillXp.repeated(player, SKILL, machine.id, 3, 50);
    }

    public static void mined(TileEntityMekanism tile) {
        var player = owner(tile);
        if (!GameplaySkillXp.eligible(player)) return;
        receipt(player, "work/miner", "survey", 24);
        GameplaySkillXp.repeated(player, SKILL, "survey", 5, 75);
    }

    public static void inspected(ServerPlayer player, TileEntityMekanism tile) {
        if (!GameplaySkillXp.eligible(player) || owner(tile) != player) return;
        receipt(player, "work/service", "service", 8);
    }

    static void collected(ServerPlayer player) {
        receipt(player, "work/collected", "survey", 8);
    }

    private static void receipt(ServerPlayer player, String flag, String activity, int xp) {
        discover(player);
        if (remember(player, flag)) GameplaySkillXp.first(player, SKILL, activity, flag, xp);
    }

    public static boolean has(ServerPlayer player, String flag) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(DATA).getBoolean(flag);
    }

    private static boolean remember(ServerPlayer player, String flag) {
        var root = player.getPersistentData();
        var persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        var progress = persisted.getCompound(DATA);
        if (progress.getBoolean(flag)) return false;
        progress.putBoolean(flag, true);
        persisted.put(DATA, progress);
        root.put(Player.PERSISTED_NBT_TAG, persisted);
        return true;
    }

    public static final class Enrollment {
        private boolean processed;
        private transient boolean checkedAdvancements;
    }
}
