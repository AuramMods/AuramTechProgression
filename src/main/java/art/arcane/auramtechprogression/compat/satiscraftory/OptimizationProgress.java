package art.arcane.auramtechprogression.compat.satiscraftory;

import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.player.PlayerSection;
import art.arcane.auram.books.CarriedGuideOpened;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import art.arcane.satiscraftory.block.SplitterBlock;
import art.arcane.satiscraftory.block.entity.ConveyorBlockEntity;
import art.arcane.satiscraftory.block.entity.CraftingMachineBlockEntity;
import art.arcane.satiscraftory.block.entity.MergerBlockEntity;
import art.arcane.satiscraftory.block.entity.SmelterBlockEntity;
import art.arcane.satiscraftory.block.entity.SplitterBlockEntity;
import art.arcane.satiscraftory.data.filter.SmartSplitterFilters;
import art.arcane.satiscraftory.data.filter.SplitterOutput;
import art.arcane.satiscraftory.menu.SmartSplitterMenu;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

public final class OptimizationProgress {
    public static final String MOD = "satiscraftory";
    public static final ResourceLocation SKILL = ResourceLocation.fromNamespaceAndPath("auram", "optimization");
    public static final ResourceLocation ICON = id("conveyor_1");
    public static final String ROUTE_MODE = "auram.optimization.route_mode";
    private static final String GUIDE = "satiscraftory:satiscraftory";
    private static final ResourceLocation BOOK = ResourceLocation.fromNamespaceAndPath("patchouli", "guide_book");
    private static final String DATA = "auram.optimization";
    private static final String OWNER = DATA + ".owner";
    private static final Set<String> STARTER_GEAR = Set.of("conveyor_1", "splitter", "merger", "smart_splitter",
            "smelter", "constructor", "assembler", "manufacturer");
    private static PlayerSection<Enrollment> enrollment;

    private OptimizationProgress() {}

    public static void install() {
        AuramSkills.register(SKILL.getPath(), "Optimization", "Route materials and run efficient working factories.", ICON, 0xF2B54D);
        CarriedGuideOpened.listen(OptimizationProgress::isGuide, OptimizationProgress::discover);
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(OptimizationProgress::crafted);
        bus.addListener(OptimizationProgress::tick);
        bus.addListener(OptimizationProgress::opened);
        bus.addListener(EventPriority.LOWEST, OptimizationProgress::placed);
    }

    public static void register(ContentRegistrar registrar) {
        enrollment = registrar.playerSection("optimization_enrollment", Enrollment.class, Enrollment::new);
        OptimizationAdaptations.register(registrar);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.tryParse(path.contains(":") ? path : MOD + ":" + path);
    }

    public static boolean eligible(Player player) {
        return player instanceof ServerPlayer serverPlayer && GameplaySkillXp.eligible(serverPlayer);
    }

    public static boolean isGuide(ItemStack stack) {
        return BOOK.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))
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
                || player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0);
    }

    public static void discover(ServerPlayer player) {
        if (!has(player, "discovery")) save(player, data -> data.putBoolean("discovery", true));
        var profile = enrollment == null ? null : AuramAdapt.profile(player);
        if (profile == null) return;
        var data = profile.section(enrollment);
        if (data.assigned) return;
        var result = AuramSkills.assign(player, SKILL);
        if (result == AuramSkills.Change.CHANGED || result == AuramSkills.Change.UNCHANGED) {
            data.assigned = true;
            GameplaySkillXp.first(player, SKILL, "discovery", "factory_work", 10);
            profile.requestSave();
        }
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !eligible(event.player) || event.player.tickCount % 20 != 0 || enrollment == null)
            return;
        var player = (ServerPlayer) event.player;
        var profile = AuramAdapt.profile(player);
        if (profile == null) return;
        var data = profile.section(enrollment);
        if (!data.checked) {
            data.checked = true;
            for (var name : STARTER_GEAR) {
                var item = BuiltInRegistries.ITEM.get(id(name));
                if (player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0)
                    work(player, "make/" + name, 7, "craft", 0, 0);
            }
        }
        if (has(player, "discovery") || isGuide(player.getMainHandItem()) || isGuide(player.getOffhandItem())) discover(player);
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !eligible(player)) return;
        var stack = event.getCrafting();
        if (isGuide(stack)) {
            work(player, "make/guide", 6, "craft", 0, 0);
            return;
        }
        var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (MOD.equals(key.getNamespace())) work(player, "make/" + key.getPath(), 7, "craft", 1, 12);
    }

    private static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel world)
                || !(event.getEntity() instanceof ServerPlayer player) || !eligible(player)) return;
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multi) {
            for (var snapshot : multi.getReplacedBlockSnapshots()) inspectPlacement(player, world.getBlockEntity(snapshot.getPos()));
        } else {
            inspectPlacement(player, world.getBlockEntity(event.getPos()));
        }
    }

    private static void inspectPlacement(ServerPlayer player, BlockEntity machine) {
        if (machine instanceof ConveyorBlockEntity belt) {
            if (belt.getEndPos() == null || machine.getPersistentData().hasUUID(OWNER)) return;
            work(player, "belt/placed", 8, "placement", 1, 12);
            var data = machine.getPersistentData();
            if (data.contains(ROUTE_MODE))
                work(player, "belt/" + data.getString(ROUTE_MODE), 7, "placement_modes", 0, 0);
            if (belt.getBeltLengthBlocks() >= 8) work(player, "belt/long_section", 8, "placement_length", 0, 0);
        } else if (!(machine instanceof SmelterBlockEntity || machine instanceof CraftingMachineBlockEntity
                || machine instanceof SplitterBlockEntity || machine instanceof MergerBlockEntity)) return;
        machine.getPersistentData().putUUID(OWNER, player.getUUID());
        machine.setChanged();
        discover(player);
    }

    public static ServerPlayer owner(BlockEntity machine) {
        if (!(machine.getLevel() instanceof ServerLevel level) || !machine.getPersistentData().hasUUID(OWNER)) return null;
        var player = level.getServer().getPlayerList().getPlayer(machine.getPersistentData().getUUID(OWNER));
        return player != null && player.serverLevel() == level && eligible(player) ? player : null;
    }

    public static void delivered(ConveyorBlockEntity belt) {
        var player = owner(belt);
        if (player == null) return;
        work(player, "belt/delivery", 10, "delivery", 1, 15);
        work(player, "belt/delivered/" + type(belt), 7, "delivery_tier", 0, 0);
    }

    public static void produced(CraftingMachineBlockEntity machine, ItemStack result) {
        var player = owner(machine);
        if (player == null || result.isEmpty()) return;
        String type = type(machine);
        work(player, "machine/craft", 9, "production", 1, 16);
        work(player, "machine/" + type, 10, "production_tier", 0, 0);
        if (machine.spec().inputSlots() > 1) work(player, "machine/multistage", 7, "production_advanced", 0, 0);
    }

    public static String type(BlockEntity machine) {
        return BuiltInRegistries.BLOCK.getKey(machine.getBlockState().getBlock()).getPath();
    }

    public static int powerCost(BlockEntity machine, int nativeCost, OptimizationAdaptations.Perk perk) {
        int percent = OptimizationAdaptations.benefit(owner(machine), perk);
        return nativeCost - (int) ((long) nativeCost * percent / 100);
    }

    private static void opened(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !eligible(player)
                || !(event.getContainer() instanceof SmartSplitterMenu menu)) return;
        int detail = OptimizationAdaptations.benefit(player, OptimizationAdaptations.Perk.READOUT);
        if (detail == 0) return;
        var splitter = menu.splitter();
        var world = player.serverLevel();
        var input = splitter.getBlockState().getValue(SplitterBlock.INPUT_FACING);
        var report = new ArrayList<String>();
        for (var lane : SplitterOutput.values()) {
            String line = name(lane) + " " + name(splitter.mode(lane));
            if (detail >= 2) {
                int templates = 0;
                for (int slot = 0; slot < SmartSplitterFilters.FILTER_SLOTS; slot++)
                    if (!splitter.template(lane, slot).isEmpty()) templates++;
                line += " (" + templates + "/" + SmartSplitterFilters.FILTER_SLOTS + " filters)";
            }
            if (detail >= 3) {
                var direction = lane.direction(input);
                var target = splitter.getBlockPos().relative(direction);
                var receiver = world.hasChunkAt(target) ? world.getBlockEntity(target) : null;
                line += receiver != null && receiver.getCapability(ForgeCapabilities.ITEM_HANDLER, direction.getOpposite()).isPresent()
                        ? " connected" : " no receiver";
            }
            report.add(line);
        }
        player.sendSystemMessage(Component.literal("Satiscraftory routing · " + String.join(" | ", report)));
    }

    private static String name(Enum<?> value) {
        String key = value.name().toLowerCase(Locale.ROOT);
        return Character.toUpperCase(key.charAt(0)) + key.substring(1);
    }

    public static void work(ServerPlayer player, String proof, int first, String activity, int repeat, int cap) {
        if (!eligible(player)) return;
        discover(player);
        boolean known = has(player, proof);
        if (!known) save(player, data -> data.putBoolean(proof, true));
        GameplaySkillXp.first(player, SKILL, proof, proof, first);
        if (known && repeat > 0 && onceThisTick(player, activity)) GameplaySkillXp.repeated(player, SKILL, activity, repeat, cap);
    }

    private static boolean onceThisTick(ServerPlayer player, String action) {
        String key = "activity_tick/" + action;
        long time = player.server.overworld().getGameTime();
        var data = state(player);
        if (data.contains(key) && data.getLong(key) == time) return false;
        save(player, saved -> saved.putLong(key, time));
        return true;
    }

    private static CompoundTag state(ServerPlayer player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(DATA);
    }

    private static void save(ServerPlayer player, Consumer<CompoundTag> change) {
        var root = player.getPersistentData();
        var persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        var data = persisted.getCompound(DATA);
        change.accept(data);
        persisted.put(DATA, data);
        root.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    private static final class Enrollment {
        private boolean assigned;
        private transient boolean checked;
    }
}
