package art.arcane.auramtechprogression.compat.projecte;

import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.player.PlayerSection;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import moze_intel.projecte.api.capabilities.PECapabilities;
import moze_intel.projecte.gameObjs.block_entities.CollectorMK1BlockEntity;
import moze_intel.projecte.gameObjs.block_entities.CondenserBlockEntity;
import moze_intel.projecte.gameObjs.block_entities.DMFurnaceBlockEntity;
import moze_intel.projecte.gameObjs.block_entities.RelayMK1BlockEntity;
import moze_intel.projecte.gameObjs.container.AlchBagContainer;
import moze_intel.projecte.gameObjs.container.AlchChestContainer;
import moze_intel.projecte.gameObjs.container.TransmutationContainer;
import moze_intel.projecte.api.capabilities.item.IItemCharge;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;

import java.util.Set;
import java.util.function.Consumer;

public final class EquivalenceProgress {
    public static final String MOD = "projecte";
    public static final ResourceLocation SKILL = ResourceLocation.fromNamespaceAndPath("auram", "equivalence");
    public static final ResourceLocation ICON = id("philosophers_stone");
    private static final String DATA = "auram.equivalence";
    private static final String OWNER = DATA + ".owner";
    private static final Set<String> STARTERS = Set.of("philosophers_stone", "transmutation_table", "transmutation_tablet");
    private static final Set<String> ROUTINE = Set.of("low_covalence_dust", "medium_covalence_dust", "high_covalence_dust",
            "alchemical_coal", "mobius_fuel", "aeternalis_fuel");
    private static PlayerSection<Enrollment> enrollment;

    private EquivalenceProgress() {}

    public static void install() {
        AuramSkills.register(SKILL.getPath(), "Equivalence", "Learn matter, move EMC and master working alchemy.", ICON, 0xDF9387);
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(EquivalenceProgress::crafted);
        bus.addListener(EquivalenceProgress::tick);
        bus.addListener(EquivalenceProgress::opened);
        bus.addListener(EventPriority.LOWEST, EquivalenceProgress::placed);
        bus.addListener(EventPriority.LOWEST, EquivalenceProgress::mined);
    }

    public static void register(ContentRegistrar registrar) {
        enrollment = registrar.playerSection("equivalence_enrollment", Enrollment.class, Enrollment::new);
        EquivalenceAdaptations.register(registrar);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.tryParse(path.contains(":") ? path : MOD + ":" + path);
    }

    public static boolean eligible(Player player) {
        return player instanceof ServerPlayer serverPlayer && GameplaySkillXp.eligible(serverPlayer);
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

    public static void discover(ServerPlayer player) {
        if (!has(player, "discovery")) save(player, data -> data.putBoolean("discovery", true));
        var profile = enrollment == null ? null : AuramAdapt.profile(player);
        if (profile == null) return;
        var data = profile.section(enrollment);
        if (data.assigned) return;
        var result = AuramSkills.assign(player, SKILL);
        if (result == AuramSkills.Change.CHANGED || result == AuramSkills.Change.UNCHANGED) {
            data.assigned = true;
            GameplaySkillXp.first(player, SKILL, "discovery", "first_work", 10);
            profile.requestSave();
        }
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !eligible(event.player) || event.player.tickCount % 20 != 0 || enrollment == null)
            return;
        ServerPlayer player = (ServerPlayer) event.player;
        var profile = AuramAdapt.profile(player);
        if (profile == null) return;
        var progress = profile.section(enrollment);
        if (!progress.checked) {
            progress.checked = true;
            for (String name : STARTERS) {
                var key = id(name);
                var item = BuiltInRegistries.ITEM.get(key);
                if (player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0) work(player, "craft/" + name, 8, "craft", 0, 0);
                var advancement = player.server.getAdvancements().getAdvancement(key);
                if (advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone()) discover(player);
            }
            player.getCapability(PECapabilities.KNOWLEDGE_CAPABILITY).ifPresent(account -> {
                if (account.getEmc().signum() > 0 || (!account.hasFullKnowledge() && !account.getKnowledge().isEmpty()))
                    discover(player);
            });
        }
        if (has(player, "discovery") || starter(player.getOffhandItem())
                || player.getInventory().items.stream().anyMatch(EquivalenceProgress::starter)) discover(player);
    }

    private static boolean starter(ItemStack stack) {
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return MOD.equals(id.getNamespace()) && STARTERS.contains(id.getPath());
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !eligible(player)) return;
        var result = BuiltInRegistries.ITEM.getKey(event.getCrafting().getItem());
        String name = result.getPath();
        if (!MOD.equals(result.getNamespace()) || name.equals("tome")) return;
        if (ROUTINE.contains(name) && !has(player, "discovery")) return;
        work(player, "craft/" + name, STARTERS.contains(name) ? 8 : ROUTINE.contains(name) ? 5 : 9, "craft",
                ROUTINE.contains(name) ? 1 : 0, 12);
    }

    private static void opened(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !eligible(player)) return;
        if (event.getContainer() instanceof TransmutationContainer exchange)
            work(player, exchange.hand == null ? "exchange/open" : "exchange/tablet", 6, "exchange", 0, 0);
        else if (event.getContainer() instanceof AlchBagContainer)
            work(player, "storage/bag", 7, "storage", 0, 0);
        else if (event.getContainer() instanceof AlchChestContainer)
            work(player, "storage/chest", 7, "storage", 0, 0);
    }

    private static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel world)) return;
        BlockEntity machine = world.getBlockEntity(event.getPos());
        if (!(machine instanceof CollectorMK1BlockEntity || machine instanceof RelayMK1BlockEntity
                || machine instanceof CondenserBlockEntity || machine instanceof DMFurnaceBlockEntity)) return;
        if (event.getEntity() instanceof ServerPlayer player && eligible(player))
            machine.getPersistentData().putUUID(OWNER, player.getUUID());
        else machine.getPersistentData().remove(OWNER);
        machine.setChanged();
    }

    public static ServerPlayer owner(BlockEntity machine) {
        if (!(machine.getLevel() instanceof ServerLevel level) || !machine.getPersistentData().hasUUID(OWNER)) return null;
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(machine.getPersistentData().getUUID(OWNER));
        return player != null && player.serverLevel() == level && eligible(player) ? player : null;
    }

    private static void mined(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || !eligible(player)
                || !(player.getMainHandItem().getItem() instanceof IItemCharge) || !player.hasCorrectToolForDrops(event.getState())) return;
        var tool = BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem());
        if (MOD.equals(tool.getNamespace()) && (tool.getPath().startsWith("dm_") || tool.getPath().startsWith("rm_"))
                && onceThisTick(player, "matter_break")) work(player, "field/mined/" + tool.getPath(), 7, "mining", 1, 12);
    }

    public static void burned(ServerPlayer player, ItemStack input) {
        int bonus = EquivalenceAdaptations.benefit(player, EquivalenceAdaptations.Perk.LEDGER);
        work(player, "exchange/burn", 10, "burn", 1, 16);
        if (bonus <= 0 || input.isEmpty()) return;
        String receipt = "ledger/" + BuiltInRegistries.ITEM.getKey(input.getItem());
        var state = state(player);
        long time = player.server.overworld().getGameTime();
        if (state.getBoolean(receipt) || state.contains("ledger_tick") && time - state.getLong("ledger_tick") < 20) return;
        ExperienceOrb.award(player.serverLevel(), player.position(), bonus);
        save(player, data -> {
            data.putBoolean(receipt, true);
            data.putLong("ledger_tick", time);
        });
    }

    public static void work(ServerPlayer player, String proof, int first, String activity, int repeat, int cap) {
        if (!eligible(player)) return;
        discover(player);
        boolean known = has(player, proof);
        if (!known) save(player, data -> data.putBoolean(proof, true));
        GameplaySkillXp.first(player, SKILL, proof, proof, first);
        if (known && repeat > 0 && onceThisTick(player, activity))
            GameplaySkillXp.repeated(player, SKILL, activity, repeat, cap);
    }

    private static boolean onceThisTick(ServerPlayer player, String action) {
        String key = "activity_tick/" + action;
        long tick = player.server.overworld().getGameTime();
        var state = state(player);
        if (state.contains(key) && state.getLong(key) == tick) return false;
        save(player, data -> data.putLong(key, tick));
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
