package art.arcane.auramtechprogression.compat.extremereactors;

import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.player.PlayerSection;
import art.arcane.auram.books.CarriedGuideOpened;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import it.zerono.mods.extremereactors.gamecontent.multiblock.energizer.part.EnergizerControllerEntity;
import it.zerono.mods.extremereactors.gamecontent.multiblock.fluidizer.part.FluidizerControllerEntity;
import it.zerono.mods.extremereactors.gamecontent.multiblock.reactor.part.ReactorControllerEntity;
import it.zerono.mods.extremereactors.gamecontent.multiblock.reprocessor.part.ReprocessorControllerEntity;
import it.zerono.mods.extremereactors.gamecontent.multiblock.turbine.part.TurbineControllerEntity;
import it.zerono.mods.zerocore.lib.multiblock.AbstractMultiblockController;
import it.zerono.mods.zerocore.lib.multiblock.IMultiblockPart;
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
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

public final class ExtremismProgress {
    public static final String MOD = "bigreactors";
    public static final ResourceLocation SKILL = ResourceLocation.fromNamespaceAndPath("auram", "extremism");
    public static final ResourceLocation ICON = id("basic_reactorcontroller");
    private static final String DATA = "auram.extremism";
    private static final String OWNER = DATA + ".owner";
    private static final ResourceLocation GUIDE_ITEM = ResourceLocation.fromNamespaceAndPath("patchouli", "guide_book");
    private static final String GUIDE = "bigreactors:erguide";
    private static final Set<String> STARTER_ITEMS = Set.of("basic_reactorcontroller", "reinforced_reactorcontroller",
            "basic_turbinecontroller", "reinforced_turbinecontroller", "reprocessorcontroller",
            "fluidizercontroller", "energizercontroller", "wrench", "basic_reactorcasing", "basic_reactorfuelrod");
    private static PlayerSection<Enrollment> enrollment;

    private ExtremismProgress() {}

    public static void install() {
        AuramSkills.register(SKILL.getPath(), "Extremism", "Build reactors, run turbines, and refine fuels and coil materials.", ICON, 0xE4C965);
        CarriedGuideOpened.listen(ExtremismProgress::isGuide, ExtremismProgress::readGuide);
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(ExtremismProgress::tick);
        bus.addListener(ExtremismProgress::crafted);
        bus.addListener(ExtremismProgress::smelted);
        bus.addListener(EventPriority.LOWEST, ExtremismProgress::placed);
        bus.addListener(EventPriority.LOWEST, PlantControls::tap);
        bus.addListener(EventPriority.LOWEST, PlantControls::emergency);
        bus.addListener(PlantControls::tick);
        bus.addListener(PlantControls::leave);
    }

    public static void register(ContentRegistrar registrar) {
        enrollment = registrar.playerSection("extremism_enrollment", Enrollment.class, Enrollment::new);
        ExtremismAdaptations.register(registrar);
    }

    public static ResourceLocation id(String name) {
        return ResourceLocation.tryParse(name.contains(":") ? name : MOD + ":" + name);
    }

    public static boolean isGuide(ItemStack stack) {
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
        work(player, "book/held", 6, "reading", 0, 0);
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || enrollment == null || player.tickCount % 20 != 0 || !GameplaySkillXp.eligible(player)) return;
        var profile = AuramAdapt.profile(player);
        if (profile == null || !profile.isReady()) return;
        var data = profile.section(enrollment);
        if (!data.checked) {
            data.checked = true;
            for (String starter : STARTER_ITEMS) {
                var item = BuiltInRegistries.ITEM.get(id(starter));
                if (player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0)
                    work(player, "craft/" + starter, 7, "fabrication", 0, 0);
            }
        }
        if (!has(player, "discovery") && (isGuide(player.getMainHandItem()) || isGuide(player.getOffhandItem())))
            readGuide(player);
        if (!data.assigned && has(player, "discovery")) discover(player);
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var stack = event.getCrafting();
        if (isGuide(stack)) {
            work(player, "book/crafted", 6, "reading", 0, 0);
            return;
        }
        var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (MOD.equals(key.getNamespace()) && (STARTER_ITEMS.contains(key.getPath()) || has(player, "discovery")))
            work(player, "craft/" + key.getPath(), 7, "fabrication", 1, 16);
    }

    private static void smelted(PlayerEvent.ItemSmeltedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !has(player, "discovery")) return;
        var key = BuiltInRegistries.ITEM.getKey(event.getSmelting().getItem());
        if (MOD.equals(key.getNamespace()))
            work(player, "smelt/" + key.getPath(), 6, "refining", 1, 12);
    }

    private static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)
                || !GameplaySkillXp.eligible(player)) return;
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multi) {
            for (var snapshot : multi.getReplacedBlockSnapshots()) bind(player, level.getBlockEntity(snapshot.getPos()));
        } else {
            bind(player, level.getBlockEntity(event.getPos()));
        }
    }

    static void bind(ServerPlayer player, BlockEntity part) {
        if (part != null && isController(part)) {
            part.getPersistentData().putUUID(OWNER, player.getUUID());
            part.setChanged();
        }
    }

    public static boolean isController(BlockEntity part) {
        return part instanceof ReactorControllerEntity || part instanceof TurbineControllerEntity
                || part instanceof ReprocessorControllerEntity || part instanceof FluidizerControllerEntity
                || part instanceof EnergizerControllerEntity;
    }

    public static UUID assembledOwner(Collection<? extends IMultiblockPart<?>> parts) {
        UUID owner = null;
        for (var part : parts) {
            if (!(part instanceof BlockEntity block) || !isController(block)) continue;
            var data = block.getPersistentData();
            if (!data.hasUUID(OWNER)) return null;
            var candidate = data.getUUID(OWNER);
            if (owner != null && !owner.equals(candidate)) return null;
            owner = candidate;
        }
        return owner;
    }

    public static ServerPlayer operator(Object machine) {
        if (!(machine instanceof AbstractMultiblockController<?> controller)
                || !controller.isAssembled() || !(controller.getWorld() instanceof ServerLevel world)
                || !(machine instanceof OwnedWorkshop workshop)) return null;
        var owner = workshop.auram$extremismOwner();
        if (owner == null) return null;
        var player = world.getServer().getPlayerList().getPlayer(owner);
        return GameplaySkillXp.eligible(player) && player.level() == world ? player : null;
    }

    public interface OwnedWorkshop {
        UUID auram$extremismOwner();
    }

    private static void discover(ServerPlayer player) {
        var profile = enrollment == null ? null : AuramAdapt.profile(player);
        if (profile == null) return;
        var data = profile.section(enrollment);
        if (data.assigned) return;
        var result = AuramSkills.assign(player, SKILL);
        if (result == AuramSkills.Change.CHANGED || result == AuramSkills.Change.UNCHANGED) {
            data.assigned = true;
            GameplaySkillXp.first(player, SKILL, "discovery", "extremism", 10);
            profile.requestSave();
        }
    }

    public static void machineWork(ServerPlayer player, String proof, int first, String activity, int repeat, int cap) {
        if (player == null) return;
        if (player.server.overworld().getGameTime() % 20 != 0 && has(player, proof)) return;
        work(player, proof, first, activity, repeat, cap);
    }

    public static void work(Player actor, String proof, int first, String activity, int repeat, int cap) {
        if (!(actor instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        var data = state(player);
        boolean known = data.getBoolean(proof);
        if (!known || !data.getBoolean("discovery")) {
            data.putBoolean("discovery", true);
            data.putBoolean(proof, true);
            var root = player.getPersistentData();
            var persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
            persisted.put(DATA, data);
            root.put(Player.PERSISTED_NBT_TAG, persisted);
        }
        if (!AuramSkills.isAssigned(player, SKILL)) discover(player);
        GameplaySkillXp.first(player, SKILL, proof, proof, first);
        if (known && repeat > 0) {
            long now = player.server.overworld().getGameTime();
            String tick = "activity_tick/" + activity;
            if (!data.contains(tick) || data.getLong(tick) != now) {
                data.putLong(tick, now);
                GameplaySkillXp.repeated(player, SKILL, activity, repeat, cap);
            }
        }
    }

    private static CompoundTag state(ServerPlayer player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(DATA);
    }

    private static final class Enrollment {
        private boolean assigned;
        private transient boolean checked;
    }
}
