package art.arcane.auramtechprogression.compat.thermal;

import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.player.PlayerSection;
import art.arcane.auram.books.CarriedGuideOpened;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;

import java.util.Set;

public final class ThermodynamicsProgress {
    private static final String MOD = "thermal";
    public static final ResourceLocation SKILL = ResourceLocation.fromNamespaceAndPath("auram", "thermodynamics");
    public static final ResourceLocation ICON = id("wrench");
    private static final ResourceLocation GUIDE_ITEM = ResourceLocation.fromNamespaceAndPath("patchouli", "guide_book");
    private static final String GUIDE = "thermal:guidebook";
    private static final String DATA = "auram.thermodynamics";
    private static final String OWNER = DATA + ".operator";
    private static final Set<String> STARTERS = Set.of("wrench", "machine_frame", "dynamo_stirling", "watering_can",
            "energy_duct", "underwater_minecart", "flux_drill");
    private static final Set<String> ORES = Set.of("tin_ore", "deepslate_tin_ore", "lead_ore", "deepslate_lead_ore",
            "silver_ore", "deepslate_silver_ore", "nickel_ore", "deepslate_nickel_ore", "apatite_ore",
            "deepslate_apatite_ore", "cinnabar_ore", "deepslate_cinnabar_ore", "niter_ore", "deepslate_niter_ore",
            "sulfur_ore", "deepslate_sulfur_ore", "oil_sand", "oil_red_sand", "rubberwood_log");
    private static final Set<String> CROPS = Set.of("amaranth", "barley", "corn", "flax", "onion", "radish", "rice",
            "sadiroot", "spinach", "bell_pepper", "eggplant", "green_bean", "peanut", "strawberry", "tomato",
            "coffee", "tea", "glowstone_mushroom", "gunpowder_mushroom", "redstone_mushroom", "slime_mushroom", "frost_melon");
    private static final Set<String> DUCTS = Set.of("energy_duct", "fluid_duct", "fluid_duct_windowed", "item_buffer");
    private static final Set<String> INTEGRATIONS = Set.of("thermal:rose_gold_ingot", "thermal:steel_ingot",
            "create:builders_tea", "create:zinc_dust", "farmersdelight:cabbage", "farmersdelight:rice",
            "mekanism:fluorite_gem", "mysticalagriculture:air_essence", "refinedstorage:quartz_enriched_iron",
            "tconstruct:slimesteel_ingot", "biomesoplenty:blue_hydrangea", "quark:ancient_log");

    private static PlayerSection<Enrollment> enrollment;

    private ThermodynamicsProgress() {}

    public static void install() {
        AuramSkills.register(SKILL.getPath(), "Thermodynamics",
                "Work with Thermal machines, fuels, fluid networks, cultivation, tools and rails.", ICON, 0xEBA15F);
        ThermalControls.install();
        CarriedGuideOpened.listen(ThermodynamicsProgress::isGuide, ThermodynamicsProgress::readGuide);
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(ThermodynamicsProgress::tick);
        bus.addListener(ThermodynamicsProgress::crafted);
        bus.addListener(ThermodynamicsProgress::smelted);
        bus.addListener(EventPriority.LOWEST, ThermodynamicsProgress::placed);
        bus.addListener(EventPriority.LOWEST, ThermodynamicsProgress::broken);
    }

    public static void register(ContentRegistrar registrar) {
        enrollment = registrar.playerSection("thermodynamics_enrollment", Enrollment.class, Enrollment::new);
        ThermodynamicsAdaptations.register(registrar);
    }

    public static ResourceLocation id(String key) {
        return ResourceLocation.tryParse(key.contains(":") ? key : MOD + ":" + key);
    }

    private static boolean isGuide(ItemStack stack) {
        return GUIDE_ITEM.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))
                && stack.hasTag() && GUIDE.equals(stack.getTag().getString("patchouli:book"));
    }

    public static boolean has(ServerPlayer player, String proof) {
        return state(player).getBoolean(proof);
    }

    public static boolean qualifies(ServerPlayer player, String proof) {
        if (!proof.startsWith("gear/")) return has(player, proof);
        var key = id(proof.substring(5));
        var item = key == null ? Items.AIR : BuiltInRegistries.ITEM.get(key);
        return item != Items.AIR && (player.getOffhandItem().is(item)
                || player.getInventory().items.stream().anyMatch(stack -> stack.is(item))
                || player.getInventory().armor.stream().anyMatch(stack -> stack.is(item))
                || player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0);
    }

    private static void readGuide(ServerPlayer player) {
        work(player, "book/held", Activity.READING);
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 20 != 0 || !GameplaySkillXp.eligible(player) || enrollment == null) return;
        var profile = AuramAdapt.profile(player);
        if (profile == null) return;
        var entry = profile.section(enrollment);
        if (!entry.checked) {
            entry.checked = true;
            profile.requestSave();
            for (String starter : STARTERS) {
                var item = BuiltInRegistries.ITEM.get(id(starter));
                if (item != Items.AIR && player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0)
                    work(player, "craft/" + starter, Activity.CRAFTING);
            }
        }
        if (!has(player, "discovery") && (isGuide(player.getMainHandItem()) || isGuide(player.getOffhandItem())))
            readGuide(player);
        if (has(player, "discovery")) enroll(player);
        var data = state(player);
        if (data.contains("pending")) {
            var pending = data.getCompound("pending");
            for (String proof : pending.getAllKeys())
                GameplaySkillXp.first(player, SKILL, proof, proof, pending.getInt(proof));
            data.remove("pending");
        }
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var stack = event.getCrafting();
        if (isGuide(stack)) {
            work(player, "book/crafted", Activity.READING);
            return;
        }
        var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (isThermal(key) && (STARTERS.contains(key.getPath()) || has(player, "discovery")
                || device(key.getPath()))) work(player, "craft/" + key.getPath(), Activity.CRAFTING);
    }

    private static void smelted(PlayerEvent.ItemSmeltedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !has(player, "discovery")) return;
        var key = BuiltInRegistries.ITEM.getKey(event.getSmelting().getItem());
        if (isThermal(key)) work(player, "smelt/" + key.getPath(), Activity.SMELTING);
    }

    private static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        var key = BuiltInRegistries.BLOCK.getKey(event.getPlacedBlock().getBlock());
        if (!isThermal(key)) return;
        var path = key.getPath();
        BlockEntity block = event.getLevel().getBlockEntity(event.getPos());
        if (device(path) && block != null) {
            block.getPersistentData().putUUID(OWNER, player.getUUID());
            block.setChanged();
            work(player, "placed/" + path, Activity.INSTALLATION);
        } else if (path.endsWith("_rail") && ModList.get().isLoaded("thermal_locomotion")) {
            work(player, "placed/" + path, Activity.INSTALLATION);
        }
    }

    private static boolean device(String path) {
        return path.startsWith("dynamo_") || path.startsWith("device_") || path.startsWith("machine_")
                || DUCTS.contains(path);
    }

    private static boolean isThermal(ResourceLocation key) {
        return MOD.equals(key.getNamespace());
    }

    private static void broken(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        var state = event.getState();
        var key = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (!isThermal(key) || !player.hasCorrectToolForDrops(state)) return;
        if (ORES.contains(key.getPath()) && has(player, "discovery")) {
            work(player, "ore/" + key.getPath(), Activity.PROSPECTING);
            mark(player, "ore/any");
        } else if ((state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state))
                || key.getPath().equals("frost_melon")) {
            harvested(player, state);
        }
    }

    public static void harvested(Player actor, BlockState crop) {
        if (!(actor instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        var key = BuiltInRegistries.BLOCK.getKey(crop.getBlock());
        if (!isThermal(key) || !CROPS.contains(key.getPath())) return;
        work(player, "harvest/" + key.getPath(), Activity.HARVEST);
        mark(player, "harvest/any");
    }

    public static boolean wateringPlot(Level level, BlockPos pos, int radius) {
        var from = pos.offset(-radius, -2, -radius);
        var to = pos.offset(radius, 1, radius);
        for (var scan : BlockPos.betweenClosed(from, to)) {
            if (!level.hasChunkAt(scan)) continue;
            var state = level.getBlockState(scan);
            if (state.getBlock() instanceof FarmBlock) state = level.getBlockState(scan.above());
            var key = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            if (isThermal(key) && CROPS.contains(key.getPath())) return true;
        }
        return false;
    }

    public static ServerPlayer operator(BlockEntity block) {
        if (block == null || !(block.getLevel() instanceof ServerLevel level)) return null;
        var data = block.getPersistentData();
        if (!data.hasUUID(OWNER)) return null;
        var player = level.getServer().getPlayerList().getPlayer(data.getUUID(OWNER));
        return GameplaySkillXp.eligible(player) && player.level() == level && player.isAlive() ? player : null;
    }

    public static void machine(BlockEntity block, Set<String> integrationOutputs) {
        var player = operator(block);
        if (player == null) return;
        var id = BuiltInRegistries.BLOCK.getKey(block.getBlockState().getBlock());
        work(player, "batch/" + id.getPath(), Activity.PROCESSING);
        mark(player, "batch/any");
        if (id.equals(id("machine_chiller"))) ThermalControls.chill(block);
        for (String output : integrationOutputs) work(player, "integration/" + output, Activity.INTEGRATION);
    }

    public static boolean trackedIntegration(ItemStack stack) {
        return !stack.isEmpty() && INTEGRATIONS.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }

    public static void dynamo(BlockEntity block, int generated) {
        var player = operator(block);
        if (player == null) return;
        var key = BuiltInRegistries.BLOCK.getKey(block.getBlockState().getBlock());
        work(player, "generation/" + key.getPath(), Activity.GENERATION);
        mark(player, "generation/any");
        ThermalControls.exhaust(block, generated);
    }

    public static void energyDuct(BlockEntity duct) {
        if (duct == null || !id("energy_duct").equals(BuiltInRegistries.BLOCK.getKey(duct.getBlockState().getBlock()))) return;
        work(operator(duct), "energy/fluxduct", Activity.TRANSFER);
    }

    public static void fluid(ServerPlayer player, boolean turbo) {
        if (!GameplaySkillXp.eligible(player)) return;
        work(player, turbo ? "fluid/turbo" : "fluid/servo", Activity.TRANSFER);
        mark(player, "fluid/any");
    }

    public static void discover(ServerPlayer player) {
        mark(player, "discovery");
        enroll(player);
    }

    private static void enroll(ServerPlayer player) {
        var profile = enrollment == null ? null : AuramAdapt.profile(player);
        if (profile == null) return;
        var entry = profile.section(enrollment);
        if (entry.assigned) return;
        var change = AuramSkills.assign(player, SKILL);
        if (change != AuramSkills.Change.CHANGED && change != AuramSkills.Change.UNCHANGED) return;
        entry.assigned = true;
        profile.requestSave();
    }

    public static void work(Player actor, String proof, Activity activity) {
        if (!(actor instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        var data = state(player);
        boolean known = data.getBoolean(proof);
        if (!known) {
            mark(player, "discovery");
            mark(player, proof);
            enroll(player);
            if (AuramAdapt.profile(player) != null) {
                GameplaySkillXp.first(player, SKILL, proof, proof, activity.first);
            } else {
                var pending = state(player).getCompound("pending");
                pending.putInt(proof, activity.first);
                state(player).put("pending", pending);
            }
        } else if (activity.cap > 0) {
            String tick = "tick/" + activity.key;
            long now = player.level().getGameTime();
            if (!data.contains(tick) || now - data.getLong(tick) >= 20 || now < data.getLong(tick)) {
                data.putLong(tick, now);
                GameplaySkillXp.repeated(player, SKILL, activity.key, 1, activity.cap);
            }
        }
    }

    public static void mark(ServerPlayer player, String proof) {
        var data = state(player);
        if (data.getBoolean(proof)) return;
        data.putBoolean(proof, true);
        var root = player.getPersistentData();
        var persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        persisted.put(DATA, data);
        root.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    private static CompoundTag state(ServerPlayer player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(DATA);
    }

    public enum Activity {
        READING("reading", 6, 0),
        CRAFTING("crafting", 9, 14),
        SMELTING("smelting", 6, 12),
        INSTALLATION("installation", 8, 0),
        PROSPECTING("prospecting", 7, 14),
        HARVEST("cultivation", 9, 16),
        PROCESSING("processing", 19, 20),
        GENERATION("generation", 16, 16),
        TRANSFER("transfer", 17, 16),
        INTEGRATION("integration", 18, 0),
        TOOL("tool", 13, 18),
        WATERING("watering", 12, 14),
        DIVING("diving", 18, 12),
        EXTRACTION("extraction", 17, 16);

        private final String key;
        private final int first;
        private final int cap;

        Activity(String key, int first, int cap) {
            this.key = key;
            this.first = first;
            this.cap = cap;
        }
    }

    private static final class Enrollment {
        private boolean assigned;
        private boolean checked;
    }
}
