package art.arcane.auramtechprogression.compat.draconicevolution;

import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.player.PlayerSection;
import art.arcane.auram.books.CarriedGuideOpened;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class DraconicProgress {
    public static final ResourceLocation SKILL = ResourceLocation.fromNamespaceAndPath("auram", "draconic");
    public static final ResourceLocation ICON = nativeId("draconium_core");
    private static final String DISCOVERY = "discovery";
    private static final String RECEIPTS = "auram.draconic";
    private static final Set<String> STARTERS = Set.of("draconium_core", "wyvern_core", "crafting_core",
            "basic_crafting_injector", "crystal_binder", "energy_core", "dislocator", "generator");
    private static final Set<UUID> WAITING_FOR_PROFILE = new HashSet<>();
    private static PlayerSection<Enrollment> enrollment;

    private DraconicProgress() {}

    private static ResourceLocation nativeId(String path) {
        return ResourceLocation.fromNamespaceAndPath("draconicevolution", path);
    }

    public static String itemPath(ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals("draconicevolution") ? id.getPath() : "";
    }

    public static void install() {
        AuramSkills.register(SKILL.getPath(), "Draconic",
                "Build powered workshops, fit modular equipment, master fusion, and work safely with Chaos.",
                ICON, 0xDA9B54);
        CarriedGuideOpened.listen(stack -> itemPath(stack).equals("info_tablet"), DraconicProgress::discover);
        var bus = MinecraftForge.EVENT_BUS;
        bus.register(DraconicField.class);
        bus.addListener(DraconicProgress::login);
        bus.addListener(DraconicProgress::logout);
        bus.addListener(DraconicProgress::tick);
        bus.addListener(DraconicProgress::held);
        bus.addListener(DraconicProgress::crafted);
        bus.addListener(EventPriority.LOWEST, DraconicProgress::kill);
    }

    public static void register(ContentRegistrar registrar) {
        enrollment = registrar.playerSection("draconic_enrollment", Enrollment.class, Enrollment::new);
        DraconicAdaptations.register(registrar);
    }

    private static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) WAITING_FOR_PROFILE.add(player.getUUID());
    }

    private static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) WAITING_FOR_PROFILE.remove(player.getUUID());
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 20 != 0 || !GameplaySkillXp.eligible(player)
                || AuramAdapt.profile(player) == null) return;
        boolean login = WAITING_FOR_PROFILE.remove(player.getUUID());
        if (login) DeferredWork.get(player.server).restore(player);
        if (has(player, DISCOVERY) || holdsTablet(player)
                || (login && STARTERS.stream().map(DraconicProgress::item).anyMatch(item -> everCrafted(player, item)))) {
            discover(player);
        }
    }

    private static boolean holdsTablet(ServerPlayer player) {
        return itemPath(player.getMainHandItem()).equals("info_tablet")
                || itemPath(player.getOffhandItem()).equals("info_tablet");
    }

    private static void held(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSlot().getType() == EquipmentSlot.Type.HAND
                && itemPath(event.getTo()).equals("info_tablet") && GameplaySkillXp.eligible(player)) discover(player);
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        String path = itemPath(event.getCrafting());
        if (STARTERS.contains(path)) discover(player);
        if (!path.isEmpty() && has(player, DISCOVERY)) work(player, "made/" + path, 5);
    }

    private static void kill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || event.getEntity() == player) return;
        var entityId = BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntity().getType());
        if (entityId.equals(nativeId("draconic_guardian"))) {
            work(player, "dragon/guardian", 45);
        } else if (event.getEntity() instanceof EnderDragon && has(player, DISCOVERY)) {
            work(player, "dragon/ender", 30);
        }
    }

    public static void fusion(MinecraftServer server, UUID owner, ItemStack result, String tier) {
        String path = itemPath(result);
        if (path.isEmpty()) return;
        var actor = server.getPlayerList().getPlayer(owner);
        if (actor != null) {
            work(actor, "fusion/" + tier, 14);
            work(actor, "made/" + path, 4);
            repeat(actor, "fusion/paid", 16, 5, 75);
        } else {
            workOnReturn(server, owner, "fusion/" + tier, 14);
            workOnReturn(server, owner, "made/" + path, 4);
            workOnReturn(server, owner, "fusion/paid", 16);
        }
    }

    public static void module(Player player, ItemStack module) {
        String path = itemPath(module);
        if (!path.isEmpty()) {
            work(player, "module/" + path, 5);
            repeat(player, "module/installed", 12, 0, 0);
        }
    }

    public static void workOnReturn(MinecraftServer server, UUID owner, String proof, int firstXp) {
        var actor = server.getPlayerList().getPlayer(owner);
        if (actor != null) {
            work(actor, proof, firstXp);
            return;
        }
        var pending = DeferredWork.get(server);
        var stored = pending.players.getCompound(owner.toString());
        stored.putInt(proof, firstXp);
        pending.players.put(owner.toString(), stored);
        pending.setDirty();
    }

    public static void work(LivingEntity actor, String key, int xp) {
        repeat(actor, key, xp, 0, 0);
    }

    public static void repeat(LivingEntity actor, String key, int first, int repeat, int limit) {
        if (!(actor instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        discover(player);
        boolean known = has(player, key);
        if (!known) remember(player, key);
        GameplaySkillXp.first(player, SKILL, key, key, first);
        if (known && repeat > 0) GameplaySkillXp.repeated(player, SKILL, key, repeat, limit);
    }

    public static boolean has(ServerPlayer player, String key) {
        return player != null && player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG)
                .getCompound(RECEIPTS).getBoolean(key);
    }

    static boolean qualifies(ServerPlayer player, String key) {
        if (!key.startsWith("gear/")) return has(player, key);
        String path = key.substring(5);
        Item item = item(path);
        return item != Items.AIR && (everCrafted(player, item) || has(player, "made/" + path)
                || player.getOffhandItem().is(item) || player.getInventory().items.stream().anyMatch(stack -> stack.is(item))
                || player.getInventory().armor.stream().anyMatch(stack -> stack.is(item)));
    }

    private static Item item(String path) {
        ResourceLocation id = ResourceLocation.tryBuild("draconicevolution", path);
        return id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
    }

    private static boolean everCrafted(ServerPlayer player, Item item) {
        return item != Items.AIR && player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0;
    }

    private static void discover(ServerPlayer player) {
        remember(player, DISCOVERY);
        if (enrollment == null) return;
        var profile = AuramAdapt.profile(player);
        if (profile == null) return;
        var state = profile.section(enrollment);
        if (state.enrolled) return;
        var change = AuramSkills.assign(player, SKILL);
        if (change == AuramSkills.Change.CHANGED || change == AuramSkills.Change.UNCHANGED) {
            state.enrolled = true;
            GameplaySkillXp.first(player, SKILL, DISCOVERY, "workshop", 10);
            profile.requestSave();
        }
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

    private static final class DeferredWork extends SavedData {
        private final CompoundTag players;

        private DeferredWork(CompoundTag players) {
            this.players = players;
        }

        static DeferredWork get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(
                    DeferredWork::new, () -> new DeferredWork(new CompoundTag()), "auram_draconic_pending");
        }

        void restore(ServerPlayer player) {
            String key = player.getUUID().toString();
            if (!players.contains(key)) return;
            var stored = players.getCompound(key);
            for (String proof : stored.getAllKeys()) {
                work(player, proof, stored.getInt(proof));
            }
            players.remove(key);
            setDirty();
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            return tag.merge(players);
        }
    }

    private static final class Enrollment {
        private boolean enrolled;
    }
}
