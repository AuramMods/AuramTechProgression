package art.arcane.auramtechprogression.compat.forging;

import art.arcane.adapt.api.player.LearnOptions;
import art.arcane.adapt.api.player.LearnResult;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.playtest.TechPlaytest;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fluids.FluidStack;
import slimeknights.tconstruct.library.materials.definition.MaterialVariant;
import slimeknights.tconstruct.library.materials.definition.MaterialVariantId;
import slimeknights.tconstruct.library.tools.context.ToolHarvestContext;
import slimeknights.tconstruct.library.tools.definition.module.material.ToolPartsHook;
import slimeknights.tconstruct.library.tools.helper.ToolBuildHandler;
import slimeknights.tconstruct.library.tools.helper.ToolHarvestLogic;
import slimeknights.tconstruct.library.tools.item.IModifiable;
import slimeknights.tconstruct.library.tools.nbt.ToolStack;
import slimeknights.tconstruct.library.tools.part.IMaterialItem;
import slimeknights.tconstruct.smeltery.block.entity.CastingBlockEntity;
import static net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER;
import static net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static art.arcane.auramtechprogression.compat.forging.ForgingAdaptations.Perk;

@Mod.EventBusSubscriber(modid = "auramtechprogression")
public final class ForgingFixture {
    private static final BlockPos BASE = TechPlaytest.site("Forging");
    private static final Id SKILL = Id.parse("auram:forging");
    private static final List<String> MESSAGES = new ArrayList<>();
    private static ServerPlayer player;
    private static ServerPlayer neighbor;
    private static ServerLevel level;

    private static ServerPlayer join(String name) {
        var actor = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), name));
        TechPlaytest.join(actor, packet -> {
            if (actor == player && packet instanceof ClientboundSystemChatPacket chat) MESSAGES.add(chat.content().getString());
        });
        return actor;
    }

    @SubscribeEvent
    public static void test(TickEvent.ServerTickEvent event) {
        if (!TechPlaytest.active("Forging", event)) return;
        var server = event.getServer();
        if (server.getTickCount() < 10 || server.overworld().getGameTime() % 2 != 0) return;
        try {
            if (player == null) {
                level = server.overworld();
                for (BlockPos pos : BlockPos.betweenClosed(BASE.offset(-4, -1, -4), BASE.offset(4, -1, 4))) {
                    level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
                }
                player = join("Forging");
                neighbor = join("Observer");
                return;
            }
            var profile = AuramAdapt.profile(player);
            var position = Vec3.atBottomCenterOf(BASE.north(2));
            if (!TechPlaytest.ready(player, position) | !TechPlaytest.ready(neighbor, position)) return;
            if (server.getTickCount() < 30) return;
            ForgingProgress.discover(player);
            profile.skill(SKILL).addKnowledge(100);
            for (var perk : Perk.values()) {
                check(TechPlaytest.locked(player, SKILL, perk.id).status() == LearnResult.Status.CANCELLED,
                        perk + " locked without proof");
            }
            exercise();
            TechPlaytest.finish("Forging", null);
            LogUtils.getLogger().info("FORGING PASS");
        } catch (Throwable failure) {
            LogUtils.getLogger().error("FORGING FAIL", failure);
            TechPlaytest.finish("Forging", failure);
        }
    }

    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
        LogUtils.getLogger().info("FORGING OK {}", message);
    }

    private static void message(String expected) {
        check(MESSAGES.stream().anyMatch(text -> text.contains(expected)), "feedback: " + expected);
    }

    private static void learn(Perk perk, int rank) {
        var profile = AuramAdapt.profile(player);
        if (rank == 1) check(ForgingProgress.has(player, perk.proof) && !ForgingProgress.has(neighbor, perk.proof), perk + " personal");
        long before = profile.skill(SKILL).knowledge();
        int power = profile.power();
        var result = profile.learn(perk.id, rank, LearnOptions.paying().quietly());
        check(result.succeeded() && ForgingAdaptations.rank(player, perk) == rank
                && before - profile.skill(SKILL).knowledge() == (rank == 3 ? 4 : 3)
                && Math.abs(profile.power() - power) == (rank == 1 ? 1 : 0), perk + " " + rank + " paid " + result.status());
    }

    private static void unlock(Perk perk, java.util.function.BooleanSupplier stock) {
        TechPlaytest.unlock(player, perk.id, () -> learn(perk, 1), () -> ForgingAdaptations.rank(player, perk), stock);
    }

    private static ItemStack item(String name) {
        var stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("tconstruct:" + name)));
        if (stack.isEmpty()) throw new AssertionError(name);
        return stack;
    }

    private static MaterialVariantId metal(String name) { return MaterialVariantId.tryParse("tconstruct:" + name); }

    private static ItemStack tool(String name) {
        return ToolBuildHandler.createSingleMaterial((IModifiable) item(name).getItem(), MaterialVariant.of(metal("iron")));
    }

    private static void equip(ItemStack stack) { player.setItemInHand(InteractionHand.MAIN_HAND, stack); }
    private static void off(ItemStack stack) { player.setItemInHand(InteractionHand.OFF_HAND, stack); }

    private static void exercise() {
        player.tickCount += 5 - player.tickCount % 5;
        art.arcane.auramprogression.visibility.AdaptActions.tick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
        var field = ForgeField.session(player);
        check(field != null, "shared action session");
        var pick = tool("pickaxe");
        equip(pick);
        mine(pick);
        var cut = field.cut;
        for (int step = 0; step < 4; step++) level.setBlockAndUpdate(BASE.south(step).above(step), Blocks.STONE.defaultBlockState());
        int wear = pick.getDamageValue();
        unlock(Perk.CADENCE, () -> {
            for (int tap = 0; tap < 2; tap++) cut.use(player, BASE, Direction.NORTH, QuarryCut.Shape.STAIRS);
            return level.getBlockState(BASE).is(Blocks.STONE)
                    && level.getBlockState(BASE.south(3).above(3)).is(Blocks.STONE) && pick.getDamageValue() == wear;
        });
        cut.use(player, BASE, Direction.NORTH, QuarryCut.Shape.STAIRS);
        check(!level.isEmptyBlock(BASE) && wear == pick.getDamageValue(), "read-only cut");
        cut.use(player, BASE, Direction.NORTH, QuarryCut.Shape.STAIRS);
        check(level.isEmptyBlock(BASE.south(3).above(3)) && pick.getDamageValue() > wear,
                "native stair wear: " + wear + " -> " + pick.getDamageValue() + " at " + player.position() + " " + MESSAGES);
        learn(Perk.CADENCE, 2);
        for (var shape : List.of(QuarryCut.Shape.ARCH, QuarryCut.Shape.SHAFT)) {
            var end = shape == QuarryCut.Shape.ARCH ? BASE.above(4) : BASE.west(2);
            level.setBlockAndUpdate(BASE, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(end, Blocks.STONE.defaultBlockState());
            for (int tap = 0; tap < 2; tap++) cut.use(player, BASE, Direction.NORTH, shape);
            check(level.isEmptyBlock(end), "cut " + shape);
        }
        learn(Perk.CADENCE, 3);
        player.setShiftKeyDown(true);
        cut.use(player, BASE, Direction.NORTH, QuarryCut.Shape.CUSTOM);
        cut.use(player, BASE.east(), Direction.NORTH, QuarryCut.Shape.CUSTOM);
        player.setShiftKeyDown(false);
        level.setBlockAndUpdate(BASE, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(BASE.south(), Blocks.STONE.defaultBlockState());
        var restored = new QuarryCut();
        for (int tap = 0; tap < 2; tap++) restored.use(player, BASE, Direction.EAST, QuarryCut.Shape.CUSTOM);
        check(level.isEmptyBlock(BASE) && level.isEmptyBlock(BASE.south()), "rotated cut");
        parts(pick);
        casting(field);
        shooting(field);
        armor(field);
    }

    private static void mine(ItemStack pick) {
        level.setBlockAndUpdate(BASE, Blocks.STONE.defaultBlockState());
        var context = new ToolHarvestContext(level, player, level.getBlockState(BASE), BASE, Direction.NORTH, true, true);
        check(ToolHarvestLogic.breakExtraBlock(ToolStack.from(pick), pick, context) && level.isEmptyBlock(BASE), "native mine");
    }

    private static void parts(ItemStack pick) {
        var kit = item("repair_kit");
        ((IMaterialItem)kit.getItem()).setMaterial(kit, metal("iron"));
        var slot = new Slot(player.getInventory(), player.getInventory().selected, 0, 0);
        check(kit.getItem().overrideStackedOnOther(kit, slot, ClickAction.SECONDARY, player) && kit.isEmpty(), "paid repair kit");
        ToolStack.from(pick).setDamage(7);
        var parts = ToolPartsHook.parts(ToolStack.from(pick).getDefinition());
        off(parts.get(0).withMaterial(metal("copper")));
        var original = player.getMainHandItem().copy();
        var spare = player.getOffhandItem().copy();
        unlock(Perk.PATCH, () -> {
            FieldParts.swap(player, false);
            return ItemStack.matches(original, player.getMainHandItem()) && ItemStack.matches(spare, player.getOffhandItem());
        });
        FieldParts.swap(player, false);
        check(ToolStack.from(player.getMainHandItem()).getMaterial(0).sameVariant(metal("copper"))
                && parts.get(0).getMaterial(player.getOffhandItem()).equals(metal("iron")), "head changed; old head returned");
        learn(Perk.PATCH, 2);
        player.setShiftKeyDown(true);
        FieldParts.swap(player, false);
        player.setShiftKeyDown(false);
        check(player.getOffhandItem().isEmpty() && ToolStack.from(player.getMainHandItem()).getMaterial(0).sameVariant(metal("iron")), "mounted second head");
        FieldParts.swap(player, false);
        check(ToolStack.from(player.getMainHandItem()).getMaterial(0).sameVariant(metal("copper")), "flipped back");
        learn(Perk.PATCH, 3);
        off(new ItemStack(Items.PAPER));
        var before = player.getMainHandItem();
        FieldParts.swap(player, true);
        check(player.getMainHandItem() == before, "incomplete set refused");
        for (int index = 0; index < parts.size(); index++) player.getInventory().setItem(index + 1, parts.get(index).withMaterial(metal("iron")));
        FieldParts.swap(player, true);
        check(ToolStack.from(player.getMainHandItem()).getMaterials().getList().stream().allMatch(part -> part.sameVariant(metal("iron")))
                && player.getMainHandItem().getDamageValue() == 7 && parts.get(0).getMaterial(player.getInventory().getItem(1)).equals(metal("copper")), "whole kit with wear and returns");
    }

    private static void casting(ForgeField field) {
        player.getInventory().clearContent();
        var melt = new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse("tconstruct:molten_iron")), 4000);
        var pos = BASE.west(3);
        level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Block.byItem(item("seared_table").getItem()).defaultBlockState());
        var table = (CastingBlockEntity)level.getBlockEntity(pos);
        equip(item("pick_head_cast"));
        table.interact(player, InteractionHand.MAIN_HAND);
        int paid = table.getCapability(FLUID_HANDLER).orElseThrow(AssertionError::new).fill(melt, EXECUTE);
        for (int tick = 0; tick < 1000; tick++) CastingBlockEntity.SERVER_TICKER.tick(level, pos, level.getBlockState(pos), table);
        table.interact(player, InteractionHand.MAIN_HAND);
        check(paid > 0 && player.getInventory().countItem(item("pick_head").getItem()) == 1, "native cast " + paid);
        var pick = tool("pickaxe");
        equip(pick);
        level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Block.byItem(item("seared_ingot_tank").getItem()).defaultBlockState());
        var tank = level.getBlockEntity(pos).getCapability(FLUID_HANDLER).orElseThrow(AssertionError::new);
        int stored = tank.fill(melt, EXECUTE);
        unlock(Perk.TEMPER, () -> {
            MoltenEdge.dip(player, pos, Direction.UP);
            return tank.getFluidInTank(0).getAmount() == stored;
        });
        MoltenEdge.dip(player, pos, Direction.UP);
        check(tank.getFluidInTank(0).getAmount() == stored - 90, "coat cost");
        var drops = new AABB(BASE).inflate(1);
        level.getEntitiesOfClass(ItemEntity.class, drops).forEach(ItemEntity::discard);
        for (int block = 0; block < 17; block++) mine(pick);
        int stone = 0, cobble = 0;
        for (var drop : level.getEntitiesOfClass(ItemEntity.class, drops)) {
            if (drop.getItem().is(Items.STONE)) stone += drop.getItem().getCount();
            if (drop.getItem().is(Items.COBBLESTONE)) cobble += drop.getItem().getCount();
        }
        check(stone == 16 && cobble == 1, "16 smelted then normal: " + stone + "/" + cobble);
        var normal = zombie(BASE);
        normal.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        check(normal.hurt(player.damageSources().playerAttack(player), 8) && !normal.getItemBySlot(EquipmentSlot.CHEST).isEmpty(),
                "ordinary hit keeps armor: " + normal.getHealth() + " at " + normal.position());
        normal.discard();
        learn(Perk.TEMPER, 2);
        player.setShiftKeyDown(true);
        MoltenEdge.dip(player, pos, Direction.UP);
        player.setShiftKeyDown(false);
        check(pick.getTag().getInt("auram.moltenEdge") == -16 && tank.getFluidInTank(0).getAmount() == stored - 180,
                "second dip pays 90 mB for 16 armor hits");
        var zombie = zombie(BASE);
        zombie.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        boolean hit = zombie.hurt(player.damageSources().playerAttack(player), 8);
        var armor = zombie.getItemBySlot(EquipmentSlot.CHEST);
        int charges = pick.getTag().getInt("auram.moltenEdge");
        check(hit && armor.isEmpty() && charges == -15, "strip armor: hit=" + hit + " health=" + zombie.getHealth()
                + " charges=" + charges + " armor=" + armor + " tag=" + armor.getTag());
        learn(Perk.TEMPER, 3);
        field.edge.cast(player, BASE);
        field.tick(player);
        check(zombie.isOnFire() && !pick.getTag().contains("auram.moltenEdge"), "hot wall took remaining coat");
        zombie.discard();
    }

    private static Zombie zombie(BlockPos at) {
        var mob = new Zombie(level);
        mob.setPos(Vec3.atBottomCenterOf(at));
        level.addFreshEntity(mob);
        return mob;
    }

    private static AbstractArrow fire(ItemStack bow) {
        bow.getItem().use(level, player, InteractionHand.MAIN_HAND);
        bow.getItem().releaseUsing(bow, level, player, bow.getUseDuration() - 80);
        player.stopUsingItem();
        return level.getEntitiesOfClass(AbstractArrow.class, player.getBoundingBox().inflate(4), arrow -> arrow.getOwner() == player).get(0);
    }

    private static void anchor(ForgeField field, ItemStack bow, BlockPos pos, Direction face) {
        field.arm(player);
        var arrow = fire(bow);
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos).add(face.getStepX() * .5, .4, 0), face, pos, false);
        MinecraftForge.EVENT_BUS.post(new ProjectileImpactEvent(arrow, hit));
        arrow.discard();
    }

    private static void shooting(ForgeField field) {
        player.getInventory().clearContent();
        var bow = tool("longbow");
        equip(bow);
        off(new ItemStack(Items.ARROW, 8));
        player.getInventory().add(new ItemStack(Items.STRING, 2));
        var first = fire(bow);
        var target = zombie(BASE);
        target.hurt(player.damageSources().arrow(first, player), 3);
        target.discard();
        first.discard();
        unlock(Perk.DRAW, () -> {
            anchor(field, bow, BASE.east(3), Direction.WEST);
            var ordinary = zombie(BASE.east().north());
            field.tick(player);
            ordinary.discard();
            return !ordinary.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && player.getInventory().countItem(Items.STRING) == 2;
        });
        anchor(field, bow, BASE.east(3), Direction.WEST);
        var tripped = zombie(BASE.east().north());
        field.tick(player);
        check(tripped.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "first trip");
        tripped.discard();
        learn(Perk.DRAW, 2);
        anchor(field, bow, BASE.west(2), Direction.EAST);
        var caught = zombie(BASE);
        field.tick(player);
        check(caught.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && player.getInventory().countItem(Items.STRING) == 0, "two anchors paid");
        learn(Perk.DRAW, 3);
        field.snap(player);
        check(caught.getDeltaMovement().y > 0, "snap");
        caught.discard();
    }

    private static void armor(ForgeField field) {
        player.getInventory().clearContent();
        var plate = ToolBuildHandler.buildItemRandomMaterials((IModifiable)item("plate_chestplate").getItem(), player.getRandom());
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.ItemCraftedEvent(player, plate, new SimpleContainer(1)));
        player.setItemSlot(EquipmentSlot.CHEST, plate);
        var web = player.blockPosition();
        level.setBlockAndUpdate(web, Blocks.COBWEB.defaultBlockState());
        unlock(Perk.PLATE, () -> {
            field.shed(player);
            return web.equals(player.blockPosition()) && plate.getDamageValue() == 0;
        });
        field.shed(player);
        check(!player.blockPosition().equals(web) && plate.getDamageValue() == 8, "escape web with wear");
        level.setBlockAndUpdate(web, Blocks.AIR.defaultBlockState());
        player.setPos(Vec3.atBottomCenterOf(web));
        learn(Perk.PLATE, 2);
        var mob = zombie(BASE);
        level.setBlockAndUpdate(BASE.south(2).above(), Blocks.STONE.defaultBlockState());
        field.pin(player, mob);
        check(mob.getZ() > BASE.getZ() + 1 && plate.getDamageValue() == 16, "pin");
        learn(Perk.PLATE, 3);
        var other = zombie(BASE);
        field.recall(player);
        check(other.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "recall through mob");
        var boots = ToolBuildHandler.buildItemRandomMaterials((IModifiable)item("travelers_boots").getItem(), player.getRandom());
        player.setOnGround(false);
        player.causeFallDamage(5, 1, player.damageSources().fall());
        check(!ForgingProgress.has(player, Perk.TREAD.proof), "fall without boots does not unlock");
        player.setItemSlot(EquipmentSlot.FEET, boots);
        player.fallDistance = 5;
        player.setOnGround(true);
        player.causeFallDamage(player.fallDistance, 1, player.damageSources().fall());
        player.fallDistance = 0;
        check(ForgingProgress.has(player, Perk.TREAD.proof), "landing with boots: " + ForgingProgress.boots(boots)
                + " mayfly=" + player.getAbilities().mayfly + " " + player.gameMode.getGameModeForPlayer());
        int wear = boots.getDamageValue();
        var motion = player.getDeltaMovement();
        unlock(Perk.TREAD, () -> {
            player.setOnGround(false);
            player.setYRot(0);
            field.aim(player);
            player.setOnGround(true);
            field.tick(player);
            return motion.equals(player.getDeltaMovement()) && boots.getDamageValue() == wear;
        });
        player.setOnGround(false);
        player.setYRot(0);
        field.aim(player);
        player.setOnGround(true);
        field.tick(player);
        check(player.getDeltaMovement().z > 1 && boots.getDamageValue() == wear + 2, "aimed bounce");
        learn(Perk.TREAD, 2);
        player.setOnGround(false);
        level.setBlockAndUpdate(web.south(), Blocks.STONE.defaultBlockState());
        field.aim(player);
        check(player.getDeltaMovement().z < -1, "wall rebound");
        level.setBlockAndUpdate(web.south(), Blocks.AIR.defaultBlockState());
        learn(Perk.TREAD, 3);
        player.setShiftKeyDown(true);
        field.aim(player);
        player.setOnGround(true);
        field.tick(player);
        check(mob.getDeltaMovement().y > 0 && other.getDeltaMovement().y > 0, "pack launched");
    }
}
