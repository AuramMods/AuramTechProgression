package art.arcane.auramtechprogression.compat.enderio;

import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.player.PlayerSection;
import art.arcane.auram.books.CarriedGuideOpened;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntConsumer;

/** Personal fieldwork from the installed Ender IO backport. */
public final class EnderProgress {
    private static final String MOD = "enderio";
    public static final ResourceLocation SKILL = ResourceLocation.fromNamespaceAndPath("auram", "enderneering");
    public static final ResourceLocation ICON = id("conduit_probe");
    private static final ResourceLocation GUIDE_ITEM = ResourceLocation.fromNamespaceAndPath("patchouli", "guide_book");
    private static final String GUIDE_TAG = "enderio:guide";
    private static final String DATA = "auram.enderneering";
    private static final Set<String> ENTRY_PARTS = Set.of("void_chassis", "basic_capacitor", "stirling_generator",
            "alloy_smelter", "sag_mill", "conduit_probe");
    private static final Set<String> ENTRY_BLOCKS = Set.of("stirling_generator", "alloy_smelter", "sag_mill");
    private static final Set<String> NATIVE_ADVANCEMENTS = Set.of("place_capacitor_bank", "adventure/rich", "adventure/richer");
    private static final Map<String, Integer> JOB_XP = Map.ofEntries(
            Map.entry("alloy_smelter", 9), Map.entry("sag_mill", 9), Map.entry("vat", 12),
            Map.entry("slice_and_splice", 16), Map.entry("soul_binder", 18), Map.entry("painting_machine", 11),
            Map.entry("weather_obelisk", 20), Map.entry("fluid_tank", 8), Map.entry("pressurized_fluid_tank", 8));
    private static PlayerSection<Enrollment> enrollment;

    private EnderProgress() {}

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD, path);
    }

    public static void install() {
        AuramSkills.register(SKILL.getPath(), "Enderneering",
                "Commission machines, route resources, and build tools powered by Forge Energy and bound souls.",
                ICON, 0x69B867);
        CarriedGuideOpened.listen(EnderProgress::guide, EnderProgress::discover);
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST, EnderTools::tap);
        bus.addListener(EventPriority.LOWEST, LongShot::throwVial);
        bus.addListener(EnderTools::tick);
        bus.addListener(EnderTools::leave);
        bus.addListener(EnderProgress::onEquipmentChanged);
        bus.addListener(EnderProgress::onCraft);
        bus.addListener(EnderProgress::onPickup);
        bus.addListener(EnderProgress::onLogin);
        bus.addListener(EnderProgress::onTick);
        bus.addListener(EnderProgress::onAdvancement);
        bus.addListener(EventPriority.LOWEST, EnderProgress::onPlace);
        bus.addListener(EventPriority.LOWEST, EnderProgress::onUseItem);
        bus.addListener(EventPriority.LOWEST, EnderProgress::onUseBlock);
    }

    public static void register(ContentRegistrar registrar) {
        enrollment = registrar.playerSection("enderneering_enrollment", Enrollment.class, Enrollment::new);
        EnderAdaptations.register(registrar);
    }

    private static boolean guide(ItemStack stack) {
        return GUIDE_ITEM.equals(BuiltInRegistries.ITEM.getKey(stack.getItem())) && stack.getTag() != null
                && GUIDE_TAG.equals(stack.getTag().getString("patchouli:book"));
    }

    private static boolean reveals(ItemStack stack) {
        var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!MOD.equals(key.getNamespace())) return false;
        if (ENTRY_PARTS.contains(key.getPath())) return true;
        return key.getPath().equals("conduit") && stack.getTag() != null
                && stack.getTag().getCompound("enderio:data").getString("enderio:conduit").startsWith("enderio:");
    }

    private static boolean starterBlock(ResourceLocation key) {
        return MOD.equals(key.getNamespace()) && ENTRY_BLOCKS.contains(key.getPath());
    }

    private static void onEquipmentChanged(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSlot().getType() == EquipmentSlot.Type.HAND
                && !has(player, "discovery") && guide(event.getTo())) discover(player);
    }

    private static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getEntity() instanceof ServerPlayer player && guide(event.getItemStack())) discover(player);
    }

    private static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && !has(player, "discovery")
                && starterBlock(BuiltInRegistries.BLOCK.getKey(event.getLevel().getBlockState(event.getPos()).getBlock()))) {
            discover(player);
        }
    }

    private static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        var key = BuiltInRegistries.BLOCK.getKey(event.getPlacedBlock().getBlock());
        if (starterBlock(key)) discover(player);
        if (MOD.equals(key.getNamespace()) && has(player, "discovery")) {
            GameplaySkillXp.first(player, SKILL, "layout", key.getPath(), 5);
        }
    }

    private static void onCraft(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        ItemStack output = event.getCrafting();
        if (guide(output) || reveals(output)) discover(player);
        var key = BuiltInRegistries.ITEM.getKey(output.getItem());
        if (!has(player, "discovery") || !MOD.equals(key.getNamespace())) return;
        var grid = event.getInventory();
        int ingredients = 0;
        for (int slot = 0; slot < grid.getContainerSize(); slot++) {
            if (!grid.getItem(slot).isEmpty()) ingredients++;
        }
        if (ingredients > 1) {
            GameplaySkillXp.first(player, SKILL, "fabrication", key.getPath(), 6);
            GameplaySkillXp.repeated(player, SKILL, "fabrication", 3, 48);
        }
    }

    private static void onPickup(PlayerEvent.ItemPickupEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !has(player, "discovery") && reveals(event.getStack())) {
            discover(player);
        }
    }

    private static void onAdvancement(AdvancementEvent.AdvancementEarnEvent event) {
        var key = event.getAdvancement().getId();
        if (event.getEntity() instanceof ServerPlayer player && GameplaySkillXp.eligible(player)
                && MOD.equals(key.getNamespace()) && NATIVE_ADVANCEMENTS.contains(key.getPath())) {
            discover(player);
            GameplaySkillXp.first(player, SKILL, "storage", key.getPath(), 12);
        }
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
        if (has(player, "discovery") || guide(player.getMainHandItem()) || guide(player.getOffhandItem())) {
            discover(player);
            return;
        }
        for (ItemStack stack : player.getInventory().items) {
            if (reveals(stack)) {
                discover(player);
                return;
            }
        }
        for (String advancement : NATIVE_ADVANCEMENTS) {
            var known = player.serverLevel().getServer().getAdvancements().getAdvancement(id(advancement));
            if (known != null && player.getAdvancements().getOrStartProgress(known).isDone()) {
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
        var result = AuramSkills.assign(player, SKILL);
        if (result == AuramSkills.Change.CHANGED || result == AuramSkills.Change.UNCHANGED) {
            state.processed = true;
            profile.requestSave();
            GameplaySkillXp.first(player, SKILL, "discovery", "workshop", 18);
        }
    }

    public static ServerPlayer owner(BlockEntity machine) {
        if (!(machine instanceof OwnedMachine owned) || !(machine.getLevel() instanceof ServerLevel level)
                || machine.isRemoved()) return null;
        UUID owner = owned.getMachineOwner();
        if (owner == null) return null;
        var player = level.getServer().getPlayerList().getPlayer(owner);
        return GameplaySkillXp.eligible(player) ? player : null;
    }

    static void mark(BlockEntity machine, String proof) {
        var player = owner(machine);
        if (player != null) remember(player, proof);
    }

    public static void completed(BlockEntity machine, ResourceLocation recipe) {
        if (machine == null || recipe == null) return;
        var block = BuiltInRegistries.BLOCK.getKey(machine.getBlockState().getBlock());
        Integer xp = JOB_XP.get(block.getPath());
        if (!MOD.equals(block.getNamespace()) || xp == null) return;
        var player = owner(machine);
        if (player == null) return;
        String operation = block.getPath();
        action(player, "operation/" + operation, operation, xp + 6);
        if (MOD.equals(recipe.getNamespace()) && remember(player, "recipe/" + recipe.getPath())) {
            GameplaySkillXp.first(player, SKILL, "machine_recipe", recipe.toString(), 5);
        }
        GameplaySkillXp.repeated(player, SKILL, operation, xp, 120);
    }

    public static void litGenerator(BlockEntity machine) {
        var player = owner(machine);
        if (player != null) {
            action(player, "generation", "generation", 16);
            GameplaySkillXp.repeated(player, SKILL, "generation", 4, 40);
        }
    }

    public static void captured(Player actor, ResourceLocation entityType) {
        if (actor instanceof ServerPlayer player && GameplaySkillXp.eligible(player)) {
            action(player, "capture", "capture", 18);
            GameplaySkillXp.first(player, SKILL, "captured_species", entityType.toString(), 7);
        }
    }

    public static void travelled(Player actor) {
        if (actor instanceof ServerPlayer player && GameplaySkillXp.eligible(player)) {
            action(player, "travel", "travel", 18);
            GameplaySkillXp.repeated(player, SKILL, "travel", 3, 36);
        }
    }

    public static void glided(ServerPlayer player) {
        action(player, "glide", "field_tools", 18);
    }

    public static void levitated(Player actor) {
        if (actor instanceof ServerPlayer player) action(player, "levity", "field_tools", 26);
    }

    /** Reuses Ender IO's accepted FE route, independently of client shader subscriptions. */
    public static IntConsumer observeRoute(ServerLevel level, long[] route, IntConsumer visual) {
        if (route.length < 3) return visual;
        BlockPos source = BlockPos.of(route[0]);
        BlockPos target = BlockPos.of(route[route.length - 1]);
        return new IntConsumer() {
            private long nextCheck;
            private boolean sourceChecked;
            private boolean targetChecked;

            @Override
            public void accept(int amount) {
                visual.accept(amount);
                if (amount <= 0 || sourceChecked && targetChecked) return;
                long tick = level.getGameTime();
                if (tick < nextCheck || !level.getServer().isSameThread()) return;
                nextCheck = tick + 100;
                if (!sourceChecked) sourceChecked = checkEndpoint(level, source);
                if (!targetChecked) targetChecked = checkEndpoint(level, target);
            }
        };
    }

    private static boolean checkEndpoint(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return false;
        var blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof OwnedMachine)) return true;
        var player = owner(blockEntity);
        if (player == null) return false;
        action(player, "routed_energy", "conduits", 22);
        return true;
    }

    private static void action(ServerPlayer player, String flag, String activity, int xp) {
        if (!GameplaySkillXp.eligible(player) || !remember(player, flag)) return;
        discover(player);
        GameplaySkillXp.first(player, SKILL, activity, flag, xp);
    }

    public static boolean has(ServerPlayer player, String flag) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(DATA).getBoolean(flag);
    }

    private static boolean remember(ServerPlayer player, String flag) {
        if (has(player, flag)) return false;
        var root = player.getPersistentData();
        var persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        var progress = persisted.getCompound(DATA);
        progress.putBoolean(flag, true);
        persisted.put(DATA, progress);
        root.put(Player.PERSISTED_NBT_TAG, persisted);
        return true;
    }

    public interface OwnedMachine {
        UUID getMachineOwner();
    }

    public interface RecipeJob {
        void auram$setMachine(BlockEntity machine);
    }

    public static final class Enrollment {
        private boolean processed;
    }
}
