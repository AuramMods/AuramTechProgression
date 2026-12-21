package art.arcane.auramtechprogression.compat.accounting;

import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.player.PlayerSection;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import com.tom.storagemod.gui.StorageTerminalMenu;
import com.tom.storagemod.tile.BasicInventoryHopperBlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;

import java.util.Set;

public final class AccountingProgress {
    public static final ResourceLocation SKILL = ResourceLocation.fromNamespaceAndPath("auram", "accounting");
    public static final ResourceLocation ICON = itemId("inventory_connector");
    private static final String DATA = "auram.accounting";
    private static final String OPERATOR = "auramAccountingOperator";
    private static final Set<String> STARTERS = Set.of("storage_terminal", "crafting_terminal", "inventory_connector");
    private static final Set<String> HARDWARE = Set.of("storage_terminal", "crafting_terminal", "inventory_connector",
            "trim", "open_crate", "inventory_cable", "inventory_cable_framed", "inventory_cable_connector",
            "inventory_cable_connector_filtered", "inventory_cable_connector_framed", "inventory_proxy",
            "inventory_hopper_basic", "level_emitter", "paint_kit", "wireless_terminal", "adv_wireless_terminal",
            "item_filter", "polymorphic_item_filter", "tag_item_filter");
    private static PlayerSection<Enrollment> enrollment;

    private AccountingProgress() {}

    public static void install() {
        AuramSkills.register(SKILL.getPath(), "Accounting", "Build storage networks, move stock, and keep the books from anywhere.",
                ICON, 0x5EC2AC);
        AccountingField.install();
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(AccountingProgress::login);
        bus.addListener(AccountingProgress::tick);
        bus.addListener(AccountingProgress::crafted);
        bus.addListener(EventPriority.LOWEST, AccountingProgress::placed);
    }

    public static void register(ContentRegistrar registrar) {
        enrollment = registrar.playerSection("accounting_enrollment", Enrollment.class, Enrollment::new);
        AccountingAdaptations.register(registrar);
    }

    private static ResourceLocation itemId(String path) {
        return ResourceLocation.fromNamespaceAndPath("toms_storage", "ts." + path);
    }

    private static String hardware(Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        if (!"toms_storage".equals(id.getNamespace()) || !id.getPath().startsWith("ts.")) return "";
        return id.getPath().substring(3);
    }

    private static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) reconcile(player);
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player
                && player.tickCount % 40 == 0) reconcile(player);
    }

    private static void reconcile(ServerPlayer player) {
        if (!GameplaySkillXp.eligible(player) || enrollment == null) return;
        var profile = AuramAdapt.profile(player);
        if (profile == null || profile.section(enrollment).enrolled) return;
        if (has(player, "discovery")) {
            discover(player);
            return;
        }
        for (String starter : STARTERS) {
            if (player.getStats().getValue(Stats.ITEM_CRAFTED.get(BuiltInRegistries.ITEM.get(itemId(starter)))) > 0) {
                discover(player);
                return;
            }
        }
        if (STARTERS.contains(hardware(player.getOffhandItem().getItem()))
                || player.getInventory().items.stream().anyMatch(stack -> STARTERS.contains(hardware(stack.getItem())))) {
            discover(player);
        }
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        String part = hardware(event.getCrafting().getItem());
        if (STARTERS.contains(part)) discover(player);
        if (HARDWARE.contains(part) && has(player, "discovery")) {
            record(player, "made/" + part, 8);
            repeat(player, "hardware", 1, 20);
        }
    }

    private static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        String part = hardware(event.getPlacedBlock().getBlock().asItem());
        if (STARTERS.contains(part)) discover(player);
        if (HARDWARE.contains(part) && has(player, "discovery")) remember(player, "installed/" + part);
        if (player.level().getBlockEntity(event.getPos()) instanceof BasicInventoryHopperBlockEntity hopper) {
            setOperator(hopper, player);
        }
    }

    public static void transfer(Player user, ItemStack type, int moved, boolean deposit) {
        if (!(user instanceof ServerPlayer player) || moved <= 0 || !GameplaySkillXp.eligible(player)) return;
        String activity = deposit ? "deposit" : "withdraw";
        record(player, "desk/" + activity, 10);
        repeat(player, activity, moved >= 32 ? 3 : moved >= 8 ? 2 : 1, 30);
    }

    public static void craftedAtDesk(Player user) {
        if (!(user instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        record(player, "desk/craft", 16);
        repeat(player, "desk_craft", 3, 42);
    }

    public static void audited(Player user, int slots) {
        if (user instanceof ServerPlayer player && slots > 0) record(player, "network/audit", 14);
    }

    public static void remoteOpened(Player user, AbstractContainerMenu previous, boolean advanced, int advancedRange) {
        if (!(user instanceof ServerPlayer player) || player.containerMenu == previous
                || !(player.containerMenu instanceof StorageTerminalMenu menu) || menu.getTerminal() == null
                || !GameplaySkillXp.eligible(player)) return;
        record(player, advanced ? "remote/bound" : "remote/aimed", advanced ? 19 : 14);
        remember(player, "remote/any");
        var terminal = menu.getTerminal();
        AccountingField.link(player, terminal, advanced);
        boolean crossDimensional = terminal.getLevel() != player.level();
        double radius = 2.0 * advancedRange;
        if (advanced && (crossDimensional || terminal.getBlockPos().distToCenterSqr(player.position()) > radius * radius)) {
            record(player, "remote/beacon", 20);
        }
        if (advanced && crossDimensional) record(player, "remote/dimension", 24);
        repeat(player, "remote", 2, 16);
    }

    public static void configureHopper(BasicInventoryHopperBlockEntity hopper, Player user) {
        if (!(user instanceof ServerPlayer player) || hopper.getFilter().isEmpty()) return;
        if (setOperator(hopper, player)) record(player, "routing/filter", 11);
    }

    public static void dispatched(BlockEntity hopper) {
        ServerPlayer player = operator(hopper);
        if (player == null) return;
        record(player, "routing/dispatch", 18);
        repeat(player, "dispatch", 2, 46);
    }

    public static void configureEmitter(BlockEntity emitter, Player user) {
        if (user instanceof ServerPlayer player && setOperator(emitter, player)) {
            record(player, "stock/configure", 11);
        }
    }

    public static void signalChanged(BlockEntity emitter) {
        ServerPlayer player = operator(emitter);
        if (player == null) return;
        record(player, "stock/signal", 18);
        repeat(player, "signal", 2, 22);
    }

    public static void filterChanged(Player user) {
        if (user instanceof ServerPlayer player) record(player, "routing/endpoint", 14);
    }

    public static void linkAvailable(BlockEntity connector) {
        ServerPlayer player = operator(connector);
        if (player != null && !has(player, "remote/link")) record(player, "remote/link", 24);
    }

    public static boolean setOperator(BlockEntity tile, ServerPlayer player) {
        if (!GameplaySkillXp.eligible(player) || player.level() != tile.getLevel()) return false;
        var data = tile.getPersistentData();
        if (!data.hasUUID(OPERATOR) || !player.getUUID().equals(data.getUUID(OPERATOR))) {
            data.putUUID(OPERATOR, player.getUUID());
        }
        tile.setChanged();
        return true;
    }

    public static ServerPlayer operator(BlockEntity tile) {
        var data = tile.getPersistentData();
        if (!(tile.getLevel() instanceof ServerLevel level) || !data.hasUUID(OPERATOR)) return null;
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(data.getUUID(OPERATOR));
        return GameplaySkillXp.eligible(player) && player.level() == level ? player : null;
    }

    public static void discover(ServerPlayer player) {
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
            GameplaySkillXp.first(player, SKILL, "discovery", "ledger", 12);
            profile.requestSave();
        }
    }

    private static void record(ServerPlayer player, String key, int firstXp) {
        if (!GameplaySkillXp.eligible(player)) return;
        if (!has(player, "discovery")) discover(player);
        remember(player, key);
        GameplaySkillXp.first(player, SKILL, "milestone", key, firstXp);
    }

    private static void repeat(ServerPlayer player, String activity, int xp, int limit) {
        GameplaySkillXp.repeated(player, SKILL, activity, xp, limit);
    }

    static boolean qualifies(ServerPlayer player, String key) {
        if (!key.startsWith("hardware/")) return has(player, key);
        String part = key.substring("hardware/".length());
        if (!HARDWARE.contains(part)) return false;
        Item item = BuiltInRegistries.ITEM.get(itemId(part));
        return has(player, "made/" + part) || has(player, "installed/" + part)
                || player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0
                || player.getOffhandItem().is(item)
                || player.getInventory().items.stream().anyMatch(stack -> stack.is(item));
    }

    public static boolean has(ServerPlayer player, String key) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(DATA).getBoolean(key);
    }

    private static void remember(ServerPlayer player, String key) {
        CompoundTag root = player.getPersistentData();
        CompoundTag playerData = root.getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag ledger = playerData.getCompound(DATA);
        if (ledger.getBoolean(key)) return;
        ledger.putBoolean(key, true);
        playerData.put(DATA, ledger);
        root.put(Player.PERSISTED_NBT_TAG, playerData);
    }

    private static final class Enrollment {
        private boolean enrolled;
    }
}
