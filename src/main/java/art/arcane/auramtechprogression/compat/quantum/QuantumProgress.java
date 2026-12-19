package art.arcane.auramtechprogression.compat.quantum;

import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.player.PlayerSection;
import art.arcane.auram.books.CarriedGuideOpened;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import com.acikek.qcraft.block.AutomatedObserver;
import com.acikek.qcraft.block.QuantumOre;
import com.acikek.qcraft.block.qblock.QBlock;
import com.acikek.qcraft.block.qblock.QBlockItem;
import com.acikek.qcraft.world.state.QBlockData;
import com.acikek.qcraft.world.state.location.QBlockLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class QuantumProgress {
    public static final String MOD = "qcraft";
    public static final ResourceLocation SKILL = ResourceLocation.fromNamespaceAndPath("auram", "quantum");
    public static final ResourceLocation ICON = id("quantum_computer");
    private static final ResourceLocation BOOK = ResourceLocation.fromNamespaceAndPath("patchouli", "guide_book");
    private static final String HISTORY = "auram.quantum";
    private static final Set<String> STARTERS = Set.of("observation_essence", "superposition_essence",
            "entanglement_essence", "observer_dependent_block", "quantum_block", "automated_observer",
            "anti_observation_goggles", "quantum_computer");
    private static final Map<String, String> HISTORIC_WORK = Map.of(
            "entangled_blocks", "observe/entangled", "quantum_computer_teleport", "swap/historic");
    private static PlayerSection<Enrollment> enrollment;

    private QuantumProgress() {}

    public static void install() {
        AuramSkills.register(SKILL.getPath(), "Quantum",
                "Program quantum faces, share observations, and operate paired qCraft stations.", ICON, 0x1EC76A);
        CarriedGuideOpened.listen(QuantumProgress::guide, QuantumProgress::discover);
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(QuantumProgress::crafted);
        bus.addListener(QuantumProgress::tick);
        bus.addListener(EventPriority.LOWEST, QuantumProgress::mined);
        bus.addListener(EventPriority.LOWEST, QuantumProgress::placedObserver);
    }

    public static void register(ContentRegistrar registrar) {
        enrollment = registrar.playerSection("quantum_enrollment", Enrollment.class, Enrollment::new);
        QuantumAdaptations.register(registrar);
    }

    public static ResourceLocation id(String value) {
        return value.indexOf(':') >= 0 ? ResourceLocation.tryParse(value) : ResourceLocation.tryBuild(MOD, value);
    }

    static boolean guide(ItemStack stack) {
        return BOOK.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))
                && stack.hasTag() && "qcraft:guide".equals(stack.getTag().getString("patchouli:book"));
    }

    public static boolean has(ServerPlayer player, String key) {
        return player != null && player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG)
                .getCompound(HISTORY).getBoolean(key);
    }

    static boolean qualifies(ServerPlayer player, String proof) {
        return switch (proof) {
            case "swap/basics" -> has(player, "swap/cargo") || has(player, "swap/historic");
            case "pair/computer_known" -> has(player, "pair/computer") || has(player, "swap/historic");
            case "pair/qblock_known" -> has(player, "pair/qblock") || has(player, "observe/entangled");
            case "observe/automation_known" -> has(player, "observe/automated") || has(player, "observe/legacy_automated");
            case "observe/redstone_known" -> has(player, "observe/redstone") || has(player, "observe/legacy_redstone");
            default -> proof.startsWith("gear/") ? hasGear(player, proof.substring(5)) : has(player, proof);
        };
    }

    private static boolean hasGear(ServerPlayer player, String name) {
        var itemId = id(name);
        var item = itemId == null ? Items.AIR : BuiltInRegistries.ITEM.get(itemId);
        return item != Items.AIR && (player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0
                || player.getStats().getValue(Stats.ITEM_PICKED_UP.get(item)) > 0 || player.getOffhandItem().is(item)
                || player.getInventory().items.stream().anyMatch(stack -> stack.is(item))
                || player.getInventory().armor.stream().anyMatch(stack -> stack.is(item)));
    }

    private static boolean nativeAdvancement(ServerPlayer player, String name) {
        var advancement = player.server.getAdvancements().getAdvancement(id("qcraft/" + name));
        return advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    public static void work(Player actor, String proof, int first, String category, int repeat, int cap) {
        if (!(actor instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        discover(player);
        boolean known = has(player, proof);
        remember(player, proof);
        GameplaySkillXp.first(player, SKILL, proof, proof, first);
        if (known && repeat > 0) GameplaySkillXp.repeated(player, SKILL, category, repeat, cap);
    }

    static boolean recoverResource(ServerPlayer player, String key, int rate) {
        if (rate <= 0) return false;
        var root = player.getPersistentData();
        var persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        var progress = persisted.getCompound(HISTORY);
        String counter = "recovery/" + key;
        int balance = progress.getInt(counter) + rate;
        progress.putInt(counter, balance % 100);
        persisted.put(HISTORY, progress);
        root.put(Player.PERSISTED_NBT_TAG, persisted);
        return balance >= 100;
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        var result = event.getCrafting();
        if (guide(result)) {
            work(player, "make/guide", 7, "craft", 0, 0);
            return;
        }
        var itemId = BuiltInRegistries.ITEM.getKey(result.getItem());
        if (!MOD.equals(itemId.getNamespace())) return;

        var inputs = event.getInventory();
        if (result.getCount() == 2 && result.hasTag() && result.getTag().hasUUID("frequency")
                && contains(inputs, id("entanglement_essence"))) {
            boolean qblock = result.getItem() instanceof QBlockItem;
            work(player, qblock ? "pair/qblock" : "pair/computer", 14, "pairing", 2, 14);
            QuantumAdaptations.refund(player, QuantumAdaptations.Perk.PAIR, item("entanglement_essence"));
        } else if (result.getItem() instanceof QBlockItem) {
            String[] faces = QBlockItem.getFaces(result);
            if (faces == null) return;
            work(player, "imprint/" + itemId.getPath(), 10, "imprinting", 2, 16);
            if (result.is(item("observer_dependent_block"))
                    && Arrays.stream(faces).filter("minecraft:obsidian"::equals).count() == 5
                    && Arrays.stream(faces).anyMatch("minecraft:gold_block"::equals)) {
                work(player, "imprint/pylon", 10, "imprinting", 0, 0);
            }
            String ingredient = itemId.getPath().equals("quantum_block") ? "superposition_essence" : "observation_essence";
            if (contains(inputs, id(ingredient))) QuantumAdaptations.refund(player, QuantumAdaptations.Perk.IMPRINT, item(ingredient));
        } else if (itemId.equals(id("coolant_cell")) && contains(inputs, id("coolant_cell"))
                && contains(inputs, id("minecraft:blue_ice"))) {
            work(player, "coolant/refill", 10, "coolant", 1, 10);
            QuantumAdaptations.refund(player, QuantumAdaptations.Perk.ICE, Items.BLUE_ICE);
        } else if (STARTERS.contains(itemId.getPath()) || itemId.equals(id("coolant_cell"))) {
            work(player, "make/" + itemId.getPath(), 7, "craft", 1, 14);
        }
    }

    private static boolean contains(Container grid, ResourceLocation itemId) {
        var item = BuiltInRegistries.ITEM.get(itemId);
        return item != Items.AIR && grid.countItem(item) > 0;
    }

    private static Item item(String key) {
        return BuiltInRegistries.ITEM.get(id(key));
    }

    private static void mined(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)
                || !player.hasCorrectToolForDrops(event.getState())) return;
        if (QBlockData.get(player.serverLevel()).locations.has(event.getPos())) {
            work(player, "observe/recovered", 10, "recovery", 1, 10);
            return;
        }
        if (!(event.getState().getBlock() instanceof QuantumOre)) return;
        var block = BuiltInRegistries.BLOCK.getKey(event.getState().getBlock());
        boolean deeper = block.getPath().equals("deepslate_quantum_ore");
        work(player, deeper ? "mine/deepslate" : "mine/stone", 8, "mining", 2, 20);
        if (event.getExpToDrop() > 0) {
            remember(player, "mine/luminous");
            event.setExpToDrop(event.getExpToDrop() + QuantumAdaptations.benefit(player, QuantumAdaptations.Perk.MINE));
        }
    }

    private static void placedObserver(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getPlacedBlock().getBlock() instanceof AutomatedObserver)) return;
        var owners = ObserverOwners.get(level);
        if (event.getEntity() instanceof ServerPlayer player && GameplaySkillXp.eligible(player)) {
            owners.place(event.getPos(), player);
        } else {
            owners.remove(event.getPos());
        }
    }

    public static void forgetObserver(ServerLevel level, BlockPos pos) {
        ObserverOwners.get(level).remove(pos);
    }

    public static void observe(ServerLevel level, QBlockLocation location, boolean paired, Player actor) {
        if (!(actor instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        String type = location.type == QBlock.Type.QUANTUM ? "quantum" : "dependent";
        work(player, "observe/" + type, 9, "observation", 1, 14);
        if (paired && location.frequency.isPresent()) {
            work(player, "observe/entangled", 13, "entangled", 1, 10);
            if (!has(player, "observe/released")) trackRepeatedObservation(player, location.frequency.orElseThrow());
        }
        if (level.getBlockState(location.pos).hasBlockEntity()) {
            work(player, "observe/storage", 11, "observation", 0, 0);
            if (!has(player, "storage/isolated") && level.getBlockState(location.pos).is(Blocks.CHEST)) {
                CompoundTag saved = QBlockItem.getFaceData(location.getItemStack());
                long compartments = Arrays.stream(QBlock.Face.values()).filter(face ->
                        location.getFaceBlock(face.index) == Blocks.CHEST && !saved.getCompound(face.name())
                                .getCompound("entity").getList("Items", Tag.TAG_COMPOUND).isEmpty()).count();
                if (compartments >= 2) work(player, "storage/isolated", 14, "observation", 0, 0);
            }
        }
    }

    private static void trackRepeatedObservation(ServerPlayer player, UUID frequency) {
        CompoundTag root = player.getPersistentData();
        CompoundTag persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag progress = persisted.getCompound(HISTORY);
        String key = "last_entangled_frequency";
        if (progress.hasUUID(key) && frequency.equals(progress.getUUID(key))) {
            work(player, "observe/released", 8, "entangled", 0, 0);
        } else {
            progress.putUUID(key, frequency);
            persisted.put(HISTORY, progress);
            root.put(Player.PERSISTED_NBT_TAG, persisted);
        }
    }

    public static void automated(ServerLevel level, QBlockLocation location, BlockPos observer) {
        var owner = ObserverOwners.get(level).owner(level, observer);
        if (owner == null) return;
        work(owner, "observe/automated", 12, "automatic", 1, 12);
        if (location.type == QBlock.Type.QUANTUM && level.getBlockState(location.pos).is(Blocks.REDSTONE_BLOCK))
            work(owner, "observe/redstone", 13, "automatic", 0, 0);
    }

    public static void swapped(ServerPlayer player, int[] size) {
        work(player, "swap/cargo", 17, "swap", 2, 16);
        if (size[0] > 3 || size[1] > 1 || size[2] > 3)
            work(player, "swap/expanded", 20, "swap", 0, 0);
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
                var item = item(starter);
                if (item != Items.AIR && player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0) {
                    String proof = item instanceof QBlockItem ? "imprint/" + starter : "make/" + starter;
                    work(player, proof, 7, "history", 0, 0);
                }
            }
            if (nativeAdvancement(player, "automated_observer")) remember(player, "observe/legacy_automated");
            if (nativeAdvancement(player, "redstone_randomness")) remember(player, "observe/legacy_redstone");
            restoreOre(player, "quantum_ore", "mine/stone");
            restoreOre(player, "deepslate_quantum_ore", "mine/deepslate");
            HISTORIC_WORK.forEach((advancement, proof) -> {
                if (nativeAdvancement(player, advancement)) work(player, proof, 13, "history", 0, 0);
            });
        }
        if (has(player, "discovery") || guide(player.getMainHandItem()) || guide(player.getOffhandItem())) discover(player);
    }

    private static void restoreOre(ServerPlayer player, String ore, String proof) {
        var block = BuiltInRegistries.BLOCK.get(id(ore));
        if (block != Blocks.AIR && player.getStats().getValue(Stats.BLOCK_MINED.get(block)) > 0)
            work(player, proof, 8, "history", 0, 0);
    }

    private static void discover(ServerPlayer player) {
        remember(player, "discovery");
        if (enrollment == null) return;
        var profile = AuramAdapt.profile(player);
        if (profile == null) return;
        var state = profile.section(enrollment);
        if (state.enrolled) return;
        var change = AuramSkills.assign(player, SKILL);
        if (change == AuramSkills.Change.CHANGED || change == AuramSkills.Change.UNCHANGED) {
            state.enrolled = true;
            GameplaySkillXp.first(player, SKILL, "discovery", "field_guide", 10);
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
