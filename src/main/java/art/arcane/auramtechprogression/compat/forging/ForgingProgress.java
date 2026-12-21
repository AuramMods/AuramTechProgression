package art.arcane.auramtechprogression.compat.forging;

import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.player.PlayerSection;
import art.arcane.auram.books.CarriedGuideOpened;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.ItemFishedEvent;
import slimeknights.tconstruct.common.TinkerTags;
import slimeknights.tconstruct.library.tools.helper.ToolDamageUtil;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;
import slimeknights.tconstruct.library.tools.nbt.ToolStack;
import slimeknights.tconstruct.tools.entity.CombatFishingHook;
import slimeknights.tconstruct.tools.entity.ThrownTool;
import slimeknights.tconstruct.tables.block.entity.inventory.ModifierWorktableContainerWrapper;
import slimeknights.tconstruct.tables.block.entity.inventory.PartBuilderContainerWrapper;
import slimeknights.tconstruct.tables.block.entity.inventory.TinkerStationContainerWrapper;

import java.util.Map;
import java.util.Set;

public final class ForgingProgress {
    public static final ResourceLocation SKILL = ResourceLocation.fromNamespaceAndPath("auram", "forging");
    public static final ResourceLocation ICON = nativeId("tinker_station");
    private static final String DATA = "auram.forging";
    private static final String LAUNCHED = "auram.forging.shot";
    private static final String MOD = "tconstruct";

    private static final Set<String> MANUALS = Set.of("materials_and_you", "puny_smelting", "mighty_smelting",
            "fantastic_foundry", "tinkers_gadgetry", "encyclopedia");
    private static final Set<String> WORKSTATIONS = Set.of("part_builder", "tinker_station", "tinkers_anvil",
            "scorched_anvil", "modifier_worktable", "seared_melter", "smeltery_controller", "foundry_controller", "scorched_alloyer");
    private static final Set<String> GADGETS = Set.of("piggy_backpack", "glow_ball", "efln_ball", "clear_item_frame",
            "gold_item_frame", "diamond_item_frame", "manyullyn_item_frame", "copper_can");
    private static final Set<String> LAVA_ALLOYS = Set.of("slimesteel_ingot", "rose_gold_ingot", "amethyst_bronze_ingot",
            "pig_iron_ingot", "cinderslime_ingot");
    private static final Set<String> HOT_ALLOYS = Set.of("manyullyn_ingot", "hepatizon_ingot", "queens_slime_ingot",
            "soulsteel_ingot");
    private static final Set<String> METAL_PARTS = Set.of("pick_head", "tool_handle", "tool_binding");
    private static final Set<String> PLATE = Set.of("plate_helmet", "plate_chestplate", "plate_leggings", "plate_boots");
    private static final Set<String> TRAVEL_BOOTS = Set.of("slime_boots", "travelers_boots");
    private static final Set<String> PARTIAL_PROOFS = Set.of("world/ancient_tools", "world/slimesuit", "foundry/plate_armor");
    private static final Map<String, String> NATIVE_PROOFS = Map.ofEntries(
            Map.entry("tools/part_builder", "discovery"), Map.entry("tools/tinker_station", "discovery"),
            Map.entry("tools/tinker_tool", "discovery"), Map.entry("smeltery/melter", "discovery"),
            Map.entry("smeltery/structure", "facility/smeltery"), Map.entry("foundry/structure", "facility/foundry"),
            Map.entry("world/earth_island", "visit/earth"), Map.entry("world/sky_island", "visit/sky"),
            Map.entry("world/clay_island", "visit/clay"), Map.entry("world/blood_island", "visit/blood"),
            Map.entry("world/ender_island", "visit/ender"), Map.entry("world/ancient_tools", "travel/ancient"),
            Map.entry("world/slimesuit", "gear/slimesuit"),
            Map.entry("foundry/plate_armor", "gear/plate"));
    private static PlayerSection<Enrollment> enrollment;

    private ForgingProgress() {}

    public static void install() {
        AuramSkills.register(SKILL.getPath(), "Forging", "Build and maintain your tools, work the molten metals, and explore the slimewilds.",
                ICON, 0xDF8756);
        CarriedGuideOpened.listen(stack -> MANUALS.contains(nativeItem(stack)), ForgingProgress::discover);
        ForgeField.install();
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(ForgingProgress::heldBook);
        bus.addListener(ForgingProgress::crafted);
        bus.addListener(ForgingProgress::advancement);
        bus.addListener(ForgingProgress::criterion);
        bus.addListener(ForgingProgress::damaged);
        bus.addListener(EventPriority.LOWEST, ForgingProgress::fished);
        bus.addListener(ForgingProgress::login);
        bus.addListener(ForgingProgress::tick);
    }

    public static void register(ContentRegistrar registrar) {
        enrollment = registrar.playerSection("forging_enrollment", Enrollment.class, Enrollment::new);
        ForgingAdaptations.register(registrar);
    }

    private static ResourceLocation nativeId(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD, path);
    }

    static String nativeItem(ItemStack stack) {
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return MOD.equals(id.getNamespace()) ? id.getPath() : "";
    }

    private static void heldBook(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSlot().getType() == EquipmentSlot.Type.HAND
                && MANUALS.contains(nativeItem(event.getTo()))) discover(player);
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
        if (profile == null) return;
        var state = profile.section(enrollment);
        if (!state.checkedAdvancements) {
            state.checkedAdvancements = true;
            for (var entry : NATIVE_PROOFS.entrySet()) {
                var advancement = player.server.getAdvancements().getAdvancement(nativeId(entry.getKey()));
                if (advancement == null) continue;
                var progress = player.getAdvancements().getOrStartProgress(advancement);
                if (progress.isDone() || PARTIAL_PROOFS.contains(entry.getKey()) && progress.hasProgress()) {
                    nativeProof(player, entry.getValue());
                }
            }
        }
        if (state.discovered) return;
        if (has(player, "discovery") || MANUALS.contains(nativeItem(player.getMainHandItem()))
                || MANUALS.contains(nativeItem(player.getOffhandItem())) || WORKSTATIONS.contains(nativeItem(player.getOffhandItem()))
                || player.getInventory().items.stream().anyMatch(stack -> WORKSTATIONS.contains(nativeItem(stack)))) {
            discover(player);
        }
    }

    private static void advancement(AdvancementEvent.AdvancementEarnEvent event) {
        var id = event.getAdvancement().getId();
        if (MOD.equals(id.getNamespace()) && event.getEntity() instanceof ServerPlayer player) {
            String key = NATIVE_PROOFS.get(id.getPath());
            if (key != null) nativeProof(player, key);
        }
    }

    private static void criterion(AdvancementEvent.AdvancementProgressEvent event) {
        var id = event.getAdvancement().getId();
        if (MOD.equals(id.getNamespace()) && PARTIAL_PROOFS.contains(id.getPath())
                && event.getProgressType() == AdvancementEvent.AdvancementProgressEvent.ProgressType.GRANT
                && event.getEntity() instanceof ServerPlayer player) {
            nativeProof(player, NATIVE_PROOFS.get(id.getPath()));
        }
    }

    private static void nativeProof(ServerPlayer player, String key) {
        if ("discovery".equals(key)) discover(player);
        else record(player, key, 18);
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        ItemStack output = event.getCrafting();
        if (output.isEmpty()) return;
        if (event.getInventory() instanceof PartBuilderContainerWrapper) {
            record(player, "work/part", 10);
            repeat(player, "part", 2, 36);
        } else if (event.getInventory() instanceof TinkerStationContainerWrapper station
                && output.is(TinkerTags.Items.MODIFIABLE)) {
            stationResult(player, station.getTinkerableStack(), output);
        } else if (event.getInventory() instanceof ModifierWorktableContainerWrapper) {
            record(player, "work/worktable", 15);
            repeat(player, "worktable", 3, 36);
        } else {
            String item = nativeItem(output);
            if (MANUALS.contains(item) || WORKSTATIONS.contains(item)) record(player, "made/" + item, 10);
            if (GADGETS.contains(item)) {
                record(player, "made/" + item, 9);
                repeat(player, "gadget", 2, 24);
            }
            if (output.is(TinkerTags.Items.MODIFIABLE) && !item.isEmpty()) equipmentMade(player, output);
        }
    }

    private static void stationResult(ServerPlayer player, ItemStack input, ItemStack output) {
        if (input.isEmpty()) {
            record(player, "work/assemble", 16);
            if (output.is(TinkerTags.Items.BROAD_TOOLS)) record(player, "work/broad", 21);
            equipmentMade(player, output);
            repeat(player, "assemble", 4, 52);
            return;
        }
        if (!input.is(output.getItem()) || !input.is(TinkerTags.Items.MODIFIABLE)) return;
        var oldTool = ToolStack.from(input);
        var newTool = ToolStack.from(output);
        if (!oldTool.getMaterials().getList().equals(newTool.getMaterials().getList())) {
            record(player, "work/swap", 13);
            repeat(player, "swap", 3, 36);
        } else if (!oldTool.getUpgrades().serializeToNBT().equals(newTool.getUpgrades().serializeToNBT())) {
            record(player, "work/modify", 15);
            repeat(player, "modify", 3, 45);
        } else if (newTool.getDamage() < oldTool.getDamage()) {
            repair(player);
        }
    }

    private static void equipmentMade(ServerPlayer player, ItemStack output) {
        if (plate(output)) remember(player, "gear/made_plate");
        if (output.is(TinkerTags.Items.ARMOR)) record(player, plate(output) ? "gear/plate" : "gear/armor", 16);
        if (output.is(TinkerTags.Items.STAFFS)) record(player, "gear/staff", 17);
        if (output.is(TinkerTags.Items.RANGED)) record(player, "gear/ranged", 14);
    }

    public static void cast(ServerPlayer player, ResourceLocation recipe, ItemStack output, boolean metal) {
        if (metal && output.getItem() instanceof slimeknights.tconstruct.library.tools.part.IToolPart) remember(player, "cast/metal_part");
        if (plate(output)) remember(player, "gear/made_plate");
        record(player, "cast/finished", 17);
        if (MOD.equals(recipe.getNamespace()) && recipe.getPath().startsWith("smeltery/casts/gold/")) {
            record(player, "cast/gold", 12);
        }
        String item = nativeItem(output);
        if (METAL_PARTS.contains(item) && output.hasTag()) {
            String material = output.getTag().getString("Material");
            if (material.equals("tconstruct:iron") || material.equals("tconstruct:copper")) record(player, "cast/metal", 16);
        }
        if (LAVA_ALLOYS.contains(item) || HOT_ALLOYS.contains(item)) record(player, "cast/alloy", 20);
        if (HOT_ALLOYS.contains(item)) record(player, "cast/hot_alloy", 28);
        if (plate(output)) record(player, "gear/plate", 16);
        if (output.is(TinkerTags.Items.GADGETRY_ARMOR)) record(player, "gear/slimesuit", 20);
        repeat(player, "casting", 4, 60);
    }

    public static void harvest(ServerPlayer player, ItemStack stack) {
        record(player, "field/harvest", 12);
        if (stack.is(TinkerTags.Items.BROAD_TOOLS)) record(player, "field/broad", 15);
        repeat(player, "harvest", 2, 60);
    }

    public static void repair(ServerPlayer player) {
        record(player, "work/repair", 13);
        repeat(player, "repair", 3, 42);
    }

    public static void shot(LivingEntity shooter, Projectile projectile) {
        if (shooter instanceof ServerPlayer player && GameplaySkillXp.eligible(player)) {
            projectile.getPersistentData().putUUID(LAUNCHED, player.getUUID());
            if (!(projectile instanceof ThrownTool)) ForgeField.shot(player, projectile);
        }
    }

    public static void carried(ServerPlayer player) {
        record(player, "travel/piggyback", 18);
        repeat(player, "carrying", 2, 24);
    }

    public static void staffWorked(LivingEntity actor, IToolStackView tool) {
        if (actor instanceof ServerPlayer player && tool.hasTag(TinkerTags.Items.STAFFS)) {
            record(player, "field/staff", 16);
            repeat(player, "staff", 3, 36);
        }
    }

    private static void fished(ItemFishedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getHookEntity() instanceof CombatFishingHook
                && !event.getDrops().isEmpty()) {
            record(player, "field/fishing", 14);
            repeat(player, "fishing", 3, 36);
        }
    }

    private static void damaged(LivingDamageEvent event) {
        if (event.getAmount() <= 0 || event.getEntity().level().isClientSide) return;
        var source = event.getSource();
        if (source.getEntity() instanceof ServerPlayer player && event.getEntity() instanceof Enemy) {
            if (source.getDirectEntity() instanceof Projectile projectile && projectile.getPersistentData().hasUUID(LAUNCHED)
                    && player.getUUID().equals(projectile.getPersistentData().getUUID(LAUNCHED))) {
                if (!(projectile instanceof ThrownTool)) remember(player, "field/bow");
                record(player, "field/ranged", 15);
                if (projectile instanceof ThrownTool) record(player, "field/throw", 14);
                repeat(player, "ranged", 3, 45);
            } else if (source.is(DamageTypes.PLAYER_ATTACK) && source.getDirectEntity() == player
                    && player.getMainHandItem().is(TinkerTags.Items.MELEE) && !ToolDamageUtil.isBroken(player.getMainHandItem())) {
                record(player, "field/melee", 12);
                repeat(player, "melee", 2, 40);
            }
        }

        if (!(event.getEntity() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        boolean physical = source.is(DamageTypeTags.IS_PROJECTILE) || source.getDirectEntity() instanceof LivingEntity;
        if (physical && !source.is(DamageTypeTags.BYPASSES_ARMOR)) {
            if (source.getEntity() instanceof Enemy) {
                for (var stack : player.getArmorSlots()) {
                    if (stack.is(TinkerTags.Items.ARMOR) && !ToolDamageUtil.isBroken(stack)) {
                        record(player, "field/armor", 12);
                        repeat(player, "armor", 3, 36);
                        break;
                    }
                }
            }
        }
    }

    static boolean boots(ItemStack stack) {
        return TRAVEL_BOOTS.contains(nativeItem(stack)) && !ToolDamageUtil.isBroken(stack);
    }

    static void landed(ServerPlayer player) {
        record(player, "travel/landing", 12);
    }

    static boolean plate(ItemStack stack) {
        return PLATE.contains(nativeItem(stack)) && !ToolDamageUtil.isBroken(stack);
    }

    public static void discover(ServerPlayer player) {
        if (!GameplaySkillXp.eligible(player)) return;
        remember(player, "discovery");
        if (enrollment == null) return;
        var profile = AuramAdapt.profile(player);
        if (profile == null) return;
        var state = profile.section(enrollment);
        if (state.discovered) return;
        var assigned = AuramSkills.assign(player, SKILL);
        if (assigned == AuramSkills.Change.CHANGED || assigned == AuramSkills.Change.UNCHANGED) {
            state.discovered = true;
            GameplaySkillXp.first(player, SKILL, "discovery", "workshop", 15);
            profile.requestSave();
        }
    }

    private static void record(ServerPlayer player, String milestone, int xp) {
        if (!GameplaySkillXp.eligible(player)) return;
        if (!has(player, "discovery")) discover(player);
        remember(player, milestone);
        GameplaySkillXp.first(player, SKILL, "milestone", milestone, xp);
    }

    private static void repeat(ServerPlayer player, String activity, int xp, int limit) {
        GameplaySkillXp.repeated(player, SKILL, activity, xp, limit);
    }

    public static boolean has(ServerPlayer player, String milestone) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(DATA).getBoolean(milestone);
    }

    private static void remember(ServerPlayer player, String milestone) {
        var root = player.getPersistentData();
        var persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        var work = persisted.getCompound(DATA);
        if (work.getBoolean(milestone)) return;
        work.putBoolean(milestone, true);
        persisted.put(DATA, work);
        root.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    public static final class Enrollment {
        private boolean discovered;
        private transient boolean checkedAdvancements;
    }
}
