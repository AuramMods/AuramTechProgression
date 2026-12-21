package art.arcane.auramtechprogression.compat.projectred;

import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.player.PlayerSection;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;

import java.util.Set;

public final class ElectricianProgress {
    public static final ResourceLocation SKILL = ResourceLocation.fromNamespaceAndPath("auram", "electrician");
    public static final ResourceLocation ICON = ResourceLocation.fromNamespaceAndPath("projectred_core", "screwdriver");
    private static final String HISTORY = "auram.electrician";
    private static final Set<String> MODULES = Set.of("projectred_core", "projectred_exploration",
            "projectred_expansion", "projectred_transmission", "projectred_integration",
            "projectred_illumination", "projectred_fabrication");
    private static final Set<String> CORE_STARTERS = Set.of("screwdriver", "draw_plate", "multimeter",
            "electrotine_generator");
    private static final Set<String> EXPLORATION_STARTERS = Set.of("wool_gin", "ruby_saw", "sapphire_saw",
            "peridot_saw", "ruby_pickaxe", "sapphire_pickaxe", "peridot_pickaxe", "athame");
    private static PlayerSection<Enrollment> enrollment;

    private ElectricianProgress() {}

    public static void install() {
        AuramSkills.register(SKILL.getPath(), "Electrician",
                "Build circuits, run powered workshops, and design your own integrated gates.", ICON, 0xED9B69);
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(ElectricianProgress::tick);
        bus.addListener(ElectricianProgress::crafted);
        bus.addListener(ElectricianProgress::smelted);
        bus.addListener(EventPriority.LOWEST, ElectricianProgress::placedBlock);
        bus.addListener(EventPriority.LOWEST, ElectricianProgress::brokeOre);
        ElectricianMeter.install();
        ElectricianControls.install();
    }

    public static void register(ContentRegistrar registrar) {
        enrollment = registrar.playerSection("electrician_enrollment", Enrollment.class, Enrollment::new);
        ElectricianAdaptations.register(registrar);
    }

    static boolean projectRed(ResourceLocation id) {
        return id != null && MODULES.contains(id.getNamespace());
    }

    public static ResourceLocation itemId(String id) {
        return ResourceLocation.tryParse(id);
    }

    static ResourceLocation id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem());
    }

    private static boolean starter(ResourceLocation id) {
        return switch (id.getNamespace()) {
            case "projectred_core" -> CORE_STARTERS.contains(id.getPath());
            case "projectred_exploration" -> EXPLORATION_STARTERS.contains(id.getPath());
            case "projectred_expansion", "projectred_transmission", "projectred_integration",
                 "projectred_illumination", "projectred_fabrication" -> true;
            default -> false;
        };
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 20 != 0 || !GameplaySkillXp.eligible(player) || enrollment == null) return;
        var profile = AuramAdapt.profile(player);
        if (profile == null || profile.section(enrollment).checked) return;
        profile.section(enrollment).checked = true;
        if (has(player, "discovery") || BuiltInRegistries.ITEM.stream().anyMatch(item ->
                starter(BuiltInRegistries.ITEM.getKey(item)) && everCrafted(player, item))) {
            discover(player);
        }
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getCrafting().isEmpty()) return;
        ResourceLocation id = id(event.getCrafting());
        if (!projectRed(id) || !starter(id) && !has(player, "discovery")) return;
        work(player, "made/" + id, 4, "crafting", 1, 18);
    }

    private static void smelted(PlayerEvent.ItemSmeltedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !has(player, "discovery")) return;
        ResourceLocation id = id(event.getSmelting());
        if (projectRed(id)) work(player, "refined/" + id, 7, "refining", 1, 14);
    }

    private static void placedBlock(BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        var id = BuiltInRegistries.BLOCK.getKey(event.getPlacedBlock().getBlock());
        if (projectRed(id)) installed(player, id);
    }

    private static void brokeOre(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getPlayer() instanceof ServerPlayer player)
                || !GameplaySkillXp.eligible(player)) return;
        var id = BuiltInRegistries.BLOCK.getKey(event.getState().getBlock());
        if (!id.getNamespace().equals("projectred_exploration") || !id.getPath().endsWith("_ore")) return;
        if (!has(player, "discovery") && !id(player.getMainHandItem()).getNamespace().equals("projectred_exploration")) return;
        var pos = event.getPos().immutable();
        var level = player.serverLevel();
        player.server.tell(new TickTask(player.server.getTickCount(), () -> {
            if (player.level() == level && level.hasChunkAt(pos) && !level.getBlockState(pos).is(event.getState().getBlock())) {
                String kind = id.getPath().replaceFirst("^deepslate_", "");
                work(player, "ore/" + kind, 8, "mining", 1, 22);
            }
        }));
    }

    public static void installed(ServerPlayer player, ResourceLocation id) {
        if (!projectRed(id)) return;
        if (!starter(id) && !has(player, "discovery")) return;
        work(player, "installed/" + id, 5, "installation", 1, 24);
        if (id.getNamespace().equals("projectred_transmission")) remember(player, "wire/installed");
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
        if (!key.startsWith("gear/")) return has(player, key);
        var id = itemId(key.substring(5));
        var item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
        return item != Items.AIR && (everCrafted(player, item) || has(player, "made/" + id)
                || player.getStats().getValue(Stats.ITEM_PICKED_UP.get(item)) > 0
                || player.getOffhandItem().is(item) || player.getInventory().items.stream().anyMatch(stack -> stack.is(item))
                || player.getInventory().armor.stream().anyMatch(stack -> stack.is(item)));
    }

    private static boolean everCrafted(ServerPlayer player, Item item) {
        return player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0;
    }

    public static void discover(ServerPlayer player) {
        remember(player, "discovery");
        if (enrollment == null) return;
        var profile = AuramAdapt.profile(player);
        if (profile == null) return;
        var state = profile.section(enrollment);
        if (state.enrolled) return;
        var change = AuramSkills.assign(player, SKILL);
        if (change == AuramSkills.Change.CHANGED || change == AuramSkills.Change.UNCHANGED) {
            state.enrolled = true;
            GameplaySkillXp.first(player, SKILL, "discovery", "workshop", 10);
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
