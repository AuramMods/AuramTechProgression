package art.arcane.auramtechprogression.compat.storagous;

import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.player.PlayerSection;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import com.refinedmods.refinedstorage.api.network.grid.INetworkAwareGrid;
import com.refinedmods.refinedstorage.apiimpl.network.node.NetworkNode;
import com.refinedmods.refinedstorage.container.GridContainerMenu;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.ModList;

import java.util.Set;

public final class StoragousProgress {
    public static final String MOD = "refinedstorage";
    public static final String WIRELESS_ADDON = "refinedstorageaddons";
    public static final String EXTRA_STORAGE = "extrastorage";
    public static final ResourceLocation SKILL = ResourceLocation.fromNamespaceAndPath("auram", "storagous");
    public static final ResourceLocation ICON = id("controller");
    private static final String HISTORY = "auram.storagous";
    private static final Set<String> STARTERS = Set.of("controller", "disk_drive", "grid", "crafting_grid",
            "fluid_grid", "portable_grid", "importer", "exporter", "disk_manipulator", "crafter", "pattern_grid");
    private static PlayerSection<Enrollment> enrollment;

    private StoragousProgress() {}

    public static void install() {
        AuramSkills.register(SKILL.getPath(), "Storagous",
                "Build, operate, and automate Refined Storage networks.", ICON, 0x79BFE7);
        var bus = MinecraftForge.EVENT_BUS;
        FieldKit.install();
        bus.addListener(StoragousProgress::crafted);
        bus.addListener(StoragousProgress::openedGrid);
        bus.addListener(StoragousProgress::tick);
    }

    public static void register(ContentRegistrar registrar) {
        enrollment = registrar.playerSection("storagous_enrollment", Enrollment.class, Enrollment::new);
        StoragousAdaptations.register(registrar);
    }

    public static ResourceLocation id(String value) {
        return value.indexOf(':') >= 0 ? ResourceLocation.tryParse(value) : ResourceLocation.tryBuild(MOD, value);
    }

    private static void openedGrid(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || !(event.getContainer() instanceof GridContainerMenu menu)
                || !(menu.getGrid() instanceof INetworkAwareGrid grid)) return;
        var network = grid.getNetwork();
        if (network != null && network.canRun()) {
            work(player, "network/view", 9, "network", 0, 0);
            if (grid instanceof com.refinedmods.refinedstorage.apiimpl.network.node.GridNetworkNode node)
                FieldKit.dock(player, network, node.getPos());
        }
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var item = BuiltInRegistries.ITEM.getKey(event.getCrafting().getItem());
        if (MOD.equals(item.getNamespace())) {
            if (!STARTERS.contains(item.getPath()) && !has(player, "discovery")) return;
        } else if (!(EXTRA_STORAGE.equals(item.getNamespace()) || WIRELESS_ADDON.equals(item.getNamespace()))) {
            return;
        }
        work(player, "make/" + item, STARTERS.contains(item.getPath()) ? 10 : 6, "hardware", 1, 20);
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 20 != 0 || !GameplaySkillXp.eligible(player) || enrollment == null) return;
        var profile = AuramAdapt.profile(player);
        if (profile == null) return;
        var state = profile.section(enrollment);
        if (!state.checked) {
            state.checked = true;
            for (String starter : STARTERS) {
                var result = id(starter);
                var item = BuiltInRegistries.ITEM.get(result);
                if (player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0) {
                    work(player, "make/" + result, 10, "hardware", 0, 0);
                }
            }
        }
        if (has(player, "discovery")) discover(player);
    }

    public static ServerPlayer owner(NetworkNode node) {
        var owner = node.getOwner();
        if (owner == null || !(node.getLevel() instanceof ServerLevel level)) return null;
        var player = level.getServer().getPlayerList().getPlayer(owner);
        return GameplaySkillXp.eligible(player) ? player : null;
    }

    public static void grid(ServerPlayer player, String medium, String direction) {
        work(player, "grid/" + medium, 10, "grid", 0, 0);
        work(player, "grid/" + medium + "/" + direction, 7, "grid_transfer", 1, 22);
    }

    public static void bus(NetworkNode node, String direction, String medium) {
        var player = owner(node);
        if (player == null) return;
        work(player, "bus/transfer", 10, "bus", 0, 0);
        work(player, "bus/" + direction + "/" + medium, 9, "bus_transfer", 1, 22);
    }

    public static void disk(NetworkNode node, String medium) {
        var player = owner(node);
        if (player == null) return;
        work(player, "disk/service", 12, "disk", 0, 0);
        work(player, "disk/" + medium, 8, "disk_transfer", 1, 20);
    }

    public static void work(ServerPlayer player, String proof, int first, String category, int repeat, int cap) {
        if (!GameplaySkillXp.eligible(player)) return;
        discover(player);
        boolean known = has(player, proof);
        remember(player, proof);
        if (first > 0) GameplaySkillXp.first(player, SKILL, proof, proof, first);
        if (known && repeat > 0) GameplaySkillXp.repeated(player, SKILL, category, repeat, cap);
    }

    public static boolean has(ServerPlayer player, String key) {
        return player != null && player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG)
                .getCompound(HISTORY).getBoolean(key);
    }

    public static boolean qualifies(ServerPlayer player, String key) {
        if (key.startsWith("addon/")) return ModList.get().isLoaded(key.substring(6));
        if (!key.startsWith("gear/")) return has(player, key);
        var id = id(key.substring(5));
        var item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
        return item != Items.AIR && (player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0
                || player.getStats().getValue(Stats.ITEM_PICKED_UP.get(item)) > 0 || player.getOffhandItem().is(item)
                || player.getInventory().items.stream().anyMatch(stack -> stack.is(item)));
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
            GameplaySkillXp.first(player, SKILL, "discovery", "refined_storage_fieldwork", 10);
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
