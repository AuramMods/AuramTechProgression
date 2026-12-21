package art.arcane.auramtechprogression.compat.engineer;

import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.player.PlayerSection;
import art.arcane.auram.books.CarriedGuideOpened;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import blusunrize.immersiveengineering.api.IETags;
import blusunrize.immersiveengineering.api.multiblocks.blocks.env.IMultiblockLevel;
import blusunrize.immersiveengineering.api.multiblocks.blocks.logic.IMultiblockBE;
import blusunrize.immersiveengineering.common.blocks.metal.ChargingStationBlockEntity;
import blusunrize.immersiveengineering.common.blocks.metal.ClocheBlockEntity;
import blusunrize.immersiveengineering.common.blocks.metal.SampleDrillBlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;

import java.util.Map;
import java.util.Set;

public final class EngineerProgress {
    public static final String MOD = "immersiveengineering";
    public static final ResourceLocation SKILL = ResourceLocation.fromNamespaceAndPath("auram", "engineer");
    public static final ResourceLocation ICON = id("manual");
    private static final String HISTORY = "auram.engineer";
    private static final String OWNER = "AuramEngineerOwner";
    private static final Set<String> STARTERS = Set.of("manual", "hammer", "wirecutter", "screwdriver",
            "cokebrick", "blastbrick", "alloybrick", "workbench", "wirecoil_copper", "connector_lv");
    private static final Map<String, String> ADVANCEMENTS = Map.of(
            "connect_wire", "wire/connection", "mb_cokeoven", "form/coke_oven", "mb_blastfurnace", "form/blast_furnace",
            "buy_oremap", "survey/map");
    private static PlayerSection<Enrollment> enrollment;

    private EngineerProgress() {}

    public static void install() {
        AuramSkills.register(SKILL.getPath(), "Engineer",
                "Build power grids, run industrial machinery, and survey deposits with Immersive Engineering.", ICON, 0xD6A057);
        CarriedGuideOpened.listen(stack -> ICON.equals(BuiltInRegistries.ITEM.getKey(stack.getItem())),
                EngineerProgress::discover);
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(EngineerProgress::crafted);
        bus.addListener(EngineerProgress::boughtSurveyMap);
        bus.addListener(EngineerProgress::tick);
        bus.addListener(EventPriority.LOWEST, EngineerProgress::placed);
        bus.addListener(EventPriority.LOWEST, FieldKit::tap);
        bus.addListener(EventPriority.LOWEST, TowMotor::hook);
        bus.addListener(EventPriority.LOWEST, StormRailgun::impact);
        bus.addListener(EventPriority.LOWEST, StormRailgun::hit);
        bus.addListener(EventPriority.LOWEST, StormRailgun::strike);
        bus.addListener(FieldKit::tick);
        bus.addListener(FieldKit::leave);
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> FieldKit.clear(event.getEntity()));
        bus.addListener((PlayerEvent.Clone event) -> FieldKit.clear(event.getOriginal()));
    }

    public static void register(ContentRegistrar registrar) {
        enrollment = registrar.playerSection("engineer_enrollment", Enrollment.class, Enrollment::new);
        EngineerAdaptations.register(registrar);
    }

    public static ResourceLocation id(String name) {
        return name.indexOf(':') >= 0 ? ResourceLocation.tryParse(name) : ResourceLocation.tryBuild(MOD, name);
    }

    public static void work(Player actor, String proof, int first, String category, int repeat, int cap) {
        if (!(actor instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        discover(player);
        boolean known = has(player, proof);
        remember(player, proof);
        GameplaySkillXp.first(player, SKILL, proof, proof, first);
        if (known && repeat > 0) GameplaySkillXp.repeated(player, SKILL, category, repeat, cap);
    }

    public static void coked(ServerPlayer owner, ItemStack output) {
        if (owner == null) return;
        if (output.is(IETags.coalCoke) || output.is(IETags.getItemTag(IETags.coalCokeBlock))) remember(owner, "work/coal_coke");
        work(owner, "work/coke_oven", 12, "coking", 1, 14);
    }

    public static void establishOwner(BlockEntity machine, Player actor) {
        if (machine == null || !(actor instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)
                || machine.getLevel() != player.serverLevel() || machine.isRemoved()) return;
        var data = machine.getPersistentData();
        if (data.hasUUID(OWNER)) return;
        data.putUUID(OWNER, player.getUUID());
        machine.setChanged();
    }

    public static BlockEntity master(BlockEntity part) {
        if (!(part instanceof IMultiblockBE<?> multiblock)) return null;
        var context = multiblock.getHelper().getContext();
        return context == null ? null : master(context.getLevel());
    }

    public static BlockEntity master(IMultiblockLevel level) {
        return level instanceof EngineerMachineLevel binding ? binding.auram$engineerMaster() : null;
    }

    public static ServerPlayer owner(BlockEntity machine) {
        if (machine == null || machine.isRemoved() || !(machine.getLevel() instanceof ServerLevel level)) return null;
        var data = machine.getPersistentData();
        if (!data.hasUUID(OWNER)) return null;
        var player = level.getServer().getPlayerList().getPlayer(data.getUUID(OWNER));
        return GameplaySkillXp.eligible(player) && player.serverLevel() == level ? player : null;
    }

    public static String machineName(BlockEntity machine) {
        if (machine instanceof IMultiblockBE<?> multiblock) return multiblock.getHelper().getMultiblock().id().getPath();
        return BuiltInRegistries.BLOCK.getKey(machine.getBlockState().getBlock()).getPath();
    }

    public static boolean has(ServerPlayer player, String key) {
        return player != null && player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG)
                .getCompound(HISTORY).getBoolean(key);
    }

    static boolean qualifies(ServerPlayer player, String key) {
        if (!key.startsWith("gear/")) return has(player, key);
        var itemId = id(key.substring(5));
        var item = itemId == null ? Items.AIR : BuiltInRegistries.ITEM.get(itemId);
        return item != Items.AIR && (player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0
                || player.getStats().getValue(Stats.ITEM_PICKED_UP.get(item)) > 0 || player.getOffhandItem().is(item)
                || player.getInventory().items.stream().anyMatch(stack -> stack.is(item))
                || player.getInventory().armor.stream().anyMatch(stack -> stack.is(item)));
    }

    private static void boughtSurveyMap(AdvancementEvent.AdvancementEarnEvent event) {
        if (id("main/buy_oremap").equals(event.getAdvancement().getId()))
            work(event.getEntity(), "survey/map", 10, "survey", 0, 0);
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var item = BuiltInRegistries.ITEM.getKey(event.getCrafting().getItem());
        if (!MOD.equals(item.getNamespace())) return;
        boolean starter = STARTERS.contains(item.getPath());
        if (starter || has(player, "discovery")) work(player, "make/" + item.getPath(), starter ? 7 : 5, "craft", 1, 20);
    }

    private static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var machine = player.serverLevel().getBlockEntity(event.getPos());
        if (machine instanceof ClocheBlockEntity cloche) establishOwner(cloche.master(), player);
        else if (machine instanceof SampleDrillBlockEntity drill) establishOwner(drill.master(), player);
        else if (machine instanceof ChargingStationBlockEntity) establishOwner(machine, player);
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
                var item = BuiltInRegistries.ITEM.get(id(starter));
                if (item != Items.AIR && player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0)
                    work(player, "make/" + starter, 7, "craft", 0, 0);
            }
            ADVANCEMENTS.forEach((nativeName, proof) -> {
                var advancement = player.server.getAdvancements().getAdvancement(id("main/" + nativeName));
                if (advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone()) {
                    int xp = switch (proof) {
                        case "wire/connection" -> 11;
                        case "survey/map" -> 10;
                        default -> 14;
                    };
                    work(player, proof, xp, "history", 0, 0);
                }
            });
        }
        var manual = BuiltInRegistries.ITEM.get(ICON);
        if (has(player, "discovery") || player.getMainHandItem().is(manual) || player.getOffhandItem().is(manual))
            discover(player);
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
            GameplaySkillXp.first(player, SKILL, "discovery", "engineer_manual", 10);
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
