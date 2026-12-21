package art.arcane.auramtechprogression.compat.networking;

import appeng.api.networking.IGridNode;
import appeng.api.networking.energy.IEnergySource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.storage.cells.IBasicCellItem;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.menu.me.items.CraftingTermMenu;
import appeng.core.stats.AeStats;
import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.player.PlayerSection;
import art.arcane.auram.books.CarriedGuideOpened;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import art.arcane.auramtechprogression.mixin.networking.StorageMenuAccess;
import art.arcane.auramprogression.api.OriginAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.ModList;

import java.util.Set;

public final class NetworkingProgress {
    public static final String MOD = "ae2";
    public static final ResourceLocation SKILL = ResourceLocation.fromNamespaceAndPath("auram", "networking");
    public static final ResourceLocation ICON = id("guide");
    private static final String HISTORY = "auram.networking";
    private static final ResourceLocation UMBRAL = id("auram:umbral");
    private static final ResourceLocation MIDNIGHT = id("midnight:the_midnight");
    private static final Set<String> STARTERS = Set.of("charger", "inscriber", "energy_acceptor",
            "cable_energy_acceptor", "chest", "drive", "terminal", "crafting_terminal", "vibration_chamber");
    private static final Set<String> ADDONS = Set.of("ae2things", "megacells", "ae2wtlib", "appmek", "appflux",
            "appbot", "arseng", "appliede", "appliedpneumatics", "schematicenergistics");
    private static PlayerSection<Enrollment> enrollment;

    private NetworkingProgress() {}

    public static void install() {
        AuramSkills.register(SKILL.getPath(), "Networking",
                "Build, operate, and extend Applied Energistics ME networks.", ICON, 0x90ADEB);
        CarriedGuideOpened.listen(NetworkingProgress::isGuide, NetworkingProgress::readGuide);
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(NetworkingProgress::crafted);
        bus.addListener(NetworkingProgress::tick);
        bus.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, NetworkingTools::tap);
        bus.addListener(NetworkingTools::tick);
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                PriorityFreight.clear(player);
                CraftRescue.clear(player);
                WorkOrder.clear(player);
                PrintRun.clear(player);
            }
        });
    }

    public static void register(ContentRegistrar registrar) {
        enrollment = registrar.playerSection("networking_enrollment", Enrollment.class, Enrollment::new);
        NetworkingAdaptations.register(registrar);
    }

    public static ResourceLocation id(String value) {
        return value.indexOf(':') >= 0 ? ResourceLocation.tryParse(value) : ResourceLocation.tryBuild(MOD, value);
    }

    public static boolean isGuide(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(ICON);
    }

    public static void work(Player actor, String proof, int first, String category, int repeat, int cap) {
        if (!(actor instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        discover(player);
        boolean known = has(player, proof);
        remember(player, proof);
        GameplaySkillXp.first(player, SKILL, proof, proof, first);
        if (known && repeat > 0) GameplaySkillXp.repeated(player, SKILL, category, repeat, cap);
    }

    public static void product(Player player, String station, ItemStack result, int first) {
        if (result.isEmpty()) return;
        var item = BuiltInRegistries.ITEM.getKey(result.getItem());
        work(player, station + "/" + item, first, station, 1, 20);
    }

    public static ServerPlayer owner(IGridNode node) {
        if (node == null) return null;
        var owner = node.getOwningPlayerProfileId();
        if (owner == null) return null;
        var player = node.getLevel().getServer().getPlayerList().getPlayer(owner);
        return GameplaySkillXp.eligible(player) && player.serverLevel() == node.getLevel() ? player : null;
    }

    public static void storage(Player actor, AEKey key, String direction) {
        var medium = key instanceof AEItemKey ? "item" : key instanceof AEFluidKey ? "fluid" : "other";
        work(actor, "storage/" + medium + "/" + direction, 9, "storage", 1, 20);
    }

    public static void umbralStorage(ServerPlayer player, IEnergySource power, String direction) {
        if (!GameplaySkillXp.eligible(player) || !MIDNIGHT.equals(player.level().dimension().location())
                || !UMBRAL.equals(OriginAccess.selected(player))
                || !(player.containerMenu instanceof CraftingTermMenu menu)) return;
        var node = menu.getNetworkNode();
        if (node == null || !node.isActive() || node.getLevel() != player.level()
                || ((StorageMenuAccess) menu).auram$getPowerSource() != power) return;
        if (has(player, "umbral/storage/" + direction)) return;
        for (var drive : node.getGrid().getActiveMachines(DriveBlockEntity.class)) {
            for (int slot = 0; slot < drive.getCellCount(); slot++) {
                var cell = drive.getInternalInventory().getStackInSlot(slot);
                if (cell.getItem() instanceof IBasicCellItem basic && basic.getKeyType() == AEKeyType.items()
                        && basic.getBytes(cell) >= 4096 && drive.getOriginalCellInventory(slot) != null) {
                    remember(player, "umbral/storage/" + direction);
                    return;
                }
            }
        }
    }

    public static void bus(IGridNode node, String direction) {
        var actor = owner(node);
        work(actor, "bus/transfer", 12, "bus", 0, 0);
        work(actor, "bus/" + direction, 8, "bus_transfer", 1, 22);
    }

    public static boolean has(ServerPlayer player, String key) {
        return player != null && player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG)
                .getCompound(HISTORY).getBoolean(key);
    }

    static boolean qualifies(ServerPlayer player, String key) {
        if (key.startsWith("addon/")) return ModList.get().isLoaded(key.substring(6));
        if (!key.startsWith("gear/")) return has(player, key);
        var id = id(key.substring(5));
        var item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
        return item != Items.AIR && (player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0
                || player.getStats().getValue(Stats.ITEM_PICKED_UP.get(item)) > 0 || player.getOffhandItem().is(item)
                || player.getInventory().items.stream().anyMatch(stack -> stack.is(item)));
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var item = BuiltInRegistries.ITEM.getKey(event.getCrafting().getItem());
        var namespace = item.getNamespace();
        if (!MOD.equals(namespace) && !ADDONS.contains(namespace)) return;
        boolean starter = MOD.equals(namespace) && STARTERS.contains(item.getPath());
        if (starter || has(player, "discovery")) work(player, "make/" + item, starter ? 9 : 5, "craft", 1, 20);
    }

    private static void readGuide(ServerPlayer player) {
        work(player, "guide/held", 6, "guide", 0, 0);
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
                    work(player, "make/" + result, 9, "craft", 0, 0);
                }
            }
            restoreTransfer(player, AeStats.ItemsInserted, "in");
            restoreTransfer(player, AeStats.ItemsExtracted, "out");
        }
        if (!has(player, "guide/held") && (isGuide(player.getMainHandItem()) || isGuide(player.getOffhandItem()))) {
            readGuide(player);
        } else if (has(player, "discovery")) {
            discover(player);
        }
    }

    private static void restoreTransfer(ServerPlayer player, AeStats stat, String direction) {
        if (player.getStats().getValue(Stats.CUSTOM.get(stat.getRegistryName())) > 0) {
            work(player, "storage/item/" + direction, 9, "storage", 0, 0);
        }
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
            GameplaySkillXp.first(player, SKILL, "discovery", "ae2_operations", 10);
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
