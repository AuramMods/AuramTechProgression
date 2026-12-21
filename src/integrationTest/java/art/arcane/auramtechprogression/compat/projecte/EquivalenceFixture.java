package art.arcane.auramtechprogression.compat.projecte;

import art.arcane.adapt.api.player.LearnOptions;
import art.arcane.adapt.api.player.LearnResult;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.playtest.TechPlaytest;
import art.arcane.aurameconomy.compat.projecte.ThermalEmcMachine;
import art.arcane.auramtechprogression.compat.thermal.HeatReservoir;
import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import moze_intel.projecte.api.capabilities.block_entity.IEmcStorage.EmcAction;
import moze_intel.projecte.gameObjs.block_entities.CondenserBlockEntity;
import moze_intel.projecte.gameObjs.block_entities.DMFurnaceBlockEntity;
import moze_intel.projecte.gameObjs.block_entities.RelayMK1BlockEntity;
import moze_intel.projecte.gameObjs.container.inventory.TransmutationInventory;
import moze_intel.projecte.gameObjs.container.slots.transmutation.SlotConsume;
import moze_intel.projecte.gameObjs.items.KleinStar;
import moze_intel.projecte.gameObjs.items.RepairTalisman;
import moze_intel.projecte.utils.EMCHelper;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.ForgeInternalHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifierManager;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import java.math.BigInteger;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static art.arcane.auramtechprogression.compat.projecte.EquivalenceAdaptations.Perk;

@Mod.EventBusSubscriber(modid = "auramtechprogression")
public final class EquivalenceFixture {
    private static final BlockPos BASE = TechPlaytest.site("Equivalence");
    private static final Block MATERIAL = Blocks.OAK_PLANKS;
    private static final Id SKILL = Id.parse("auram:equivalence");
    private static final List<String> MESSAGES = new ArrayList<>();
    private static ServerPlayer player;
    private static ServerPlayer neighbor;
    private static ServerPlayer third;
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
        if (!TechPlaytest.active("Equivalence", event)) return;
        var server = event.getServer();
        if (server.getTickCount() < 10) return;
        try {
            if (player == null) {
                level = server.overworld();
                for (BlockPos pos : BlockPos.betweenClosed(BASE.offset(-4, -1, -4), BASE.offset(4, -1, 4))) {
                    level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
                }
                player = join("Equivalence");
                neighbor = join("Observer");
                third = join("Crew");
                return;
            }
            var profile = AuramAdapt.profile(player);
            var position = Vec3.atBottomCenterOf(BASE.north(2));
            if (!TechPlaytest.ready(player, position) | !TechPlaytest.ready(neighbor, position) | !TechPlaytest.ready(third, position)) return;
            neighbor.setPos(position.add(1, 0, 0));
            third.setPos(position.add(-1, 0, 0));
            EquivalenceProgress.discover(player);
            profile.skill(SKILL).addKnowledge(100);
            for (var perk : Perk.values()) {
                check(TechPlaytest.locked(player, SKILL, perk.id).status() == LearnResult.Status.CANCELLED,
                        perk + " locked without proof");
            }
            bonds();
            sweep();
            wallet(); machines(); repair();
            TechPlaytest.finish("Equivalence", null);
            LogUtils.getLogger().info("EQUIVALENCE PASS");
        } catch (Throwable failure) {
            LogUtils.getLogger().error("EQUIVALENCE FAIL", failure);
            TechPlaytest.finish("Equivalence", failure);
        }
    }

    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
        LogUtils.getLogger().info("EQUIVALENCE OK {}", message);
    }

    private static void message(String expected) {
        check(MESSAGES.stream().anyMatch(text -> text.contains(expected)), "feedback: " + expected);
    }

    private static void learn(Perk perk, int rank) {
        var profile = AuramAdapt.profile(player);
        if (rank == 1) check(EquivalenceProgress.has(player, perk.proof) && !EquivalenceProgress.has(neighbor, perk.proof), perk + " personal");
        long before = profile.skill(SKILL).knowledge();
        int power = profile.power();
        var result = profile.learn(perk.id, rank, LearnOptions.paying().quietly());
        check(result.succeeded() && EquivalenceAdaptations.rank(player, perk) == rank
                && before - profile.skill(SKILL).knowledge() == (rank == 3 ? 4 : 3)
                && Math.abs(profile.power() - power) == (rank == 1 ? 1 : 0), perk + " " + rank + " paid " + result.status());
    }

    private static void unlock(Perk perk, java.util.function.BooleanSupplier stock) {
        TechPlaytest.unlock(player, perk.id, () -> learn(perk, 1), () -> EquivalenceAdaptations.rank(player, perk), stock);
    }

    private static ItemStack item(String id) {
        var stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id.contains(":") ? id : "projecte:" + id)));
        if (stack.isEmpty()) throw new AssertionError(id);
        return stack;
    }

    private static void hold(ItemStack main, ItemStack off) {
        player.setItemInHand(InteractionHand.MAIN_HAND, main);
        player.setItemInHand(InteractionHand.OFF_HAND, off);
    }
    private static void place(String id, BlockPos pos) {
        var snapshot = BlockSnapshot.create(level.dimension(), level, pos);
        level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("projecte:" + id)).defaultBlockState());
        MinecraftForge.EVENT_BUS.post(new BlockEvent.EntityPlaceEvent(snapshot, Blocks.STONE.defaultBlockState(), player));
        check(EquivalenceProgress.owner(level.getBlockEntity(pos)) == player, "owned " + id);
    }

    private static void blast(BlockPos pos) {
        var explosion = new Explosion(level, null, pos.getX(), pos.getY(), pos.getZ(), 1, List.of(pos));
        MinecraftForge.EVENT_BUS.post(new ExplosionEvent.Detonate(level, explosion, new ArrayList<>()));
        explosion.finalizeExplosion(false);
        check(level.isEmptyBlock(pos), "native explosion destroyed block");
        MatterBond.restoreBlast(player);
    }

    private static void bonds() {
        var account = Alchemy.account(player);
        var slot = new SlotConsume(new TransmutationInventory(player), 9, 0, 0);
        slot.set(new ItemStack(Items.DIAMOND));
        check(account.getEmc().signum() > 0, "burn credited");
        var material = new ItemStack(MATERIAL);
        var price = BigInteger.valueOf(EMCHelper.getEmcValue(material));
        check(price.signum() > 0 && Alchemy.ordinary(MATERIAL.defaultBlockState()), "ordinary priced block: " + material + " " + price);
        level.setBlockAndUpdate(BASE, MATERIAL.defaultBlockState());
        var initial = account.getEmc();
        hold(new ItemStack(Items.PAPER), item("philosophers_stone"));
        unlock(Perk.LEDGER, () -> !TechPlaytest.sneakUse(player, BASE, Direction.UP)
                && initial.equals(account.getEmc()) && level.getBlockState(BASE).is(MATERIAL));
        check(TechPlaytest.sneakUse(player, BASE, Direction.UP), "bond control " + player.getMainHandItem() + "/" + player.getOffhandItem()
                + " reach " + player.canReach(BASE, 0) + " permits " + EquivalenceAdaptations.permits(player, Perk.LEDGER, 1, BASE, true));
        MatterBond.confirm(player, 1);
        check(account.getEmc().equals(initial), "cannot bond unknown block");
        slot.set(material);
        slot.set(new ItemStack(Items.COBBLESTONE));
        var before = account.getEmc();
        var learned = new ItemStack(level.getBlockState(BASE).getBlock());
        check(Alchemy.price(player, learned) == price.longValueExact(), "known block price: " + price
                + " learned=" + account.hasKnowledge(learned) + " tag=" + learned.getTag() + " balance=" + before);
        MatterBond.select(player, BASE, 1);
        MatterBond.confirm(player, 1);
        check(account.getEmc().equals(before.subtract(price)), "one price reserved: " + before + " - " + price + " -> "
                + account.getEmc() + " sneak=" + player.isShiftKeyDown() + " " + MESSAGES);
        blast(BASE);
        check(level.getBlockState(BASE).is(MATERIAL) && account.getEmc().equals(before.subtract(price)), "rebuilt once from reserve");
        learn(Perk.LEDGER, 2);
        level.setBlockAndUpdate(BASE.above(), MATERIAL.defaultBlockState());
        MatterBond.select(player, BASE, 2);
        MatterBond.select(player, BASE.above(), 2);
        message("Reserve " + Alchemy.emc(price.longValueExact() * 2));
        check(account.getEmc().equals(before.subtract(price)), "preview free");
        MatterBond.confirm(player, 2);
        blast(BASE.above());
        player.setShiftKeyDown(true);
        MatterBond.confirm(player, 2);
        MatterBond.confirm(player, 2);
        player.setShiftKeyDown(false);
        check(level.getBlockState(BASE.above()).is(MATERIAL) && account.getEmc().equals(before.subtract(price.multiply(BigInteger.TWO))), "wall, exact refund, no double refund");
        learn(Perk.LEDGER, 3);
        var corner = BASE.offset(1,1,1);
        level.setBlockAndUpdate(corner, MATERIAL.defaultBlockState());
        MatterBond.select(player, BASE, 3);
        MatterBond.select(player, corner, 3);
        MatterBond.confirm(player, 3);
        level.removeBlock(BASE, false);
        level.removeBlock(corner, false);
        denied = BASE;
        MatterBond.confirm(player, 3);
        check(level.isEmptyBlock(BASE) && level.getBlockState(corner).is(MATERIAL), "room skips denied cell");
        denied = null;
        MatterBond.confirm(player, 3);
        check(level.getBlockState(BASE).is(MATERIAL), "denied reserve preserved");
    }

    private static BlockPos denied;

    @SubscribeEvent
    public static void deny(BlockEvent.EntityPlaceEvent event) {
        if (event.getPos().equals(denied)) event.setCanceled(true);
    }

    private static void scan(BlockPos pos) {
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        var rod = player.getMainHandItem();
        rod.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
    }

    private static final class OreReceipt implements IGlobalLootModifier {
        private final Map<BlockPos, ItemStack> drops = new LinkedHashMap<>();

        @Override
        public ObjectArrayList<ItemStack> apply(ObjectArrayList<ItemStack> loot, LootContext context) {
            var state = context.getParamOrNull(LootContextParams.BLOCK_STATE);
            if (state != null && state.is(Blocks.IRON_ORE) && context.getParamOrNull(LootContextParams.THIS_ENTITY) == player) {
                var pos = BlockPos.containing(context.getParam(LootContextParams.ORIGIN));
                check(loot.size() == 1 && drops.putIfAbsent(pos, loot.get(0).copy()) == null,
                        "one native ore roll at " + pos + ": " + loot);
            }
            return loot;
        }

        @Override
        public Codec<OreReceipt> codec() {
            return Codec.unit(this);
        }

        @SuppressWarnings("unchecked")
        long trade(BlockPos ore) throws ReflectiveOperationException {
            var getManager = ForgeInternalHandler.class.getDeclaredMethod("getLootModifierManager");
            getManager.setAccessible(true);
            var manager = (LootModifierManager) getManager.invoke(null);
            var field = LootModifierManager.class.getDeclaredField("registeredLootModifiers");
            field.setAccessible(true);
            var original = (Map<ResourceLocation, IGlobalLootModifier>) field.get(manager);
            var observed = new LinkedHashMap<>(original);
            observed.put(ResourceLocation.parse("techplaytest:ore_receipt"), this);
            long price = EMCHelper.getEmcValue(player.getOffhandItem());
            field.set(manager, observed);
            try {
                check(TechPlaytest.sneakUse(player, ore, Direction.NORTH), "ore control");
            } finally {
                field.set(manager, original);
            }
            check(drops.keySet().equals(Set.of(ore, ore.east())) && price > 0, "two ore receipts and priced replacement");
            long sales = drops.values().stream().mapToLong(drop -> EMCHelper.getEmcSellValue(drop) * drop.getCount()).sum();
            return sales - 2 * price;
        }
    }

    private static void sweep() throws ReflectiveOperationException {
        var ore = BASE.south(2);
        level.setBlockAndUpdate(ore, Blocks.DIAMOND_ORE.defaultBlockState());
        hold(item("divining_rod_3"), ItemStack.EMPTY);
        unlock(Perk.DIVINING, () -> {
            scan(BASE);
            return MESSAGES.stream().noneMatch(text -> text.contains("Richest:"));
        });
        scan(BASE);
        message("Richest:");
        learn(Perk.DIVINING, 2);
        scan(BASE.east());
        message("Bearings meet at " + ore.toShortString());
        learn(Perk.DIVINING, 3);
        level.setBlockAndUpdate(ore, Blocks.IRON_ORE.defaultBlockState());
        level.setBlockAndUpdate(ore.east(), Blocks.IRON_ORE.defaultBlockState());
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(MATERIAL));
        var before = Alchemy.account(player).getEmc();
        DivinersCut.trade(player, ore);
        message("Carry a suitable pickaxe.");
        check(level.getBlockState(ore).is(Blocks.IRON_ORE) && Alchemy.account(player).getEmc().equals(before),
                "no ore or EMC change without pick");
        var pick = new ItemStack(Items.DIAMOND_PICKAXE);
        player.getInventory().setItem(12, pick);
        player.setPos(Vec3.atBottomCenterOf(BASE.south()));
        long net = new OreReceipt().trade(ore);
        var proceeds = Alchemy.account(player).getEmc().subtract(before);
        check(pick.getDamageValue() == 2 && level.getBlockState(ore).is(MATERIAL) && level.getBlockState(ore.east()).is(MATERIAL)
                && proceeds.equals(BigInteger.valueOf(net)), "two connected ore traded at native prices: wear="
                + pick.getDamageValue() + " net=" + proceeds + " expected=" + net + " blocks=" + level.getBlockState(ore)
                + "/" + level.getBlockState(ore.east()) + " " + MESSAGES.get(MESSAGES.size() - 1));
        player.setPos(Vec3.atBottomCenterOf(BASE.north(2)));
    }

    private static void wallet() {
        var pos = BASE.west(3);
        place("relay_mk1", pos);
        var relay = (RelayMK1BlockEntity) level.getBlockEntity(pos);
        relay.getInput().insertItem(0, new ItemStack(Items.COBBLESTONE, 4), false);
        relay.getOutput().insertItem(0, item("klein_star_ein"), false);
        RelayMK1BlockEntity.tickServer(level, pos, relay.getBlockState(), relay);
        var stack = relay.getOutput().extractItem(0, 1, false);
        var star = (KleinStar) stack.getItem();
        check(star.getStoredEmc(stack) > 0, "native relay charged");
        long price = EMCHelper.getEmcValue(Items.COBBLESTONE);
        star.insertEmc(stack, price * 16, EmcAction.EXECUTE);
        long before = star.getStoredEmc(stack);
        hold(stack, new ItemStack(Items.COBBLESTONE, 1));
        player.setShiftKeyDown(true);
        unlock(Perk.KLEIN, () -> {
            StarWallet.use(player, stack, star);
            return star.getStoredEmc(stack) == before && player.getOffhandItem().getCount() == 1;
        });
        StarWallet.use(player, stack, star);
        player.setShiftKeyDown(false);
        StarWallet.use(player, stack, star);
        StarWallet.use(player, stack, star);
        check(star.getStoredEmc(stack) == 0 && player.getOffhandItem().getCount() == 2, "sealed balance, limit enforced");
        player.setShiftKeyDown(true);
        hold(stack, ItemStack.EMPTY);
        StarWallet.use(player, stack, star);
        check(star.getStoredEmc(stack) == before - price, "unused funds returned");
        learn(Perk.KLEIN, 2);
        hold(stack, new ItemStack(Items.COBBLESTONE, 5));
        StarWallet.use(player, stack, star);
        lend(neighbor);
        neighbor.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.DIAMOND));
        Alchemy.account(neighbor).addKnowledge(neighbor.getOffhandItem());
        StarWallet.borrow(neighbor);
        check(neighbor.getOffhandItem().getCount() == 1, "blocked unlisted item");
        neighbor.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COBBLESTONE));
        StarWallet.borrow(neighbor);
        check(neighbor.getOffhandItem().getCount() == 2, "allowed purchase");
        learn(Perk.KLEIN, 3);
        lend(third);
        third.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COBBLESTONE));
        for (int count = 0; count < 3; count++) StarWallet.borrow(third);
        check(third.getOffhandItem().getCount() == 3, "crew share capped at half");
        hold(stack, ItemStack.EMPTY);
        StarWallet.use(player, stack, star);
        check(star.getStoredEmc(stack) == before - price * 4 && !StarWallet.borrow(neighbor), "return exactly unspent and revoke");
        hold(stack, new ItemStack(Items.COBBLESTONE));
        StarWallet.use(player, stack, star);
        var replacement = item("klein_star_ein");
        hold(replacement, ItemStack.EMPTY);
        StarWallet.use(player, replacement, star);
        hold(stack, ItemStack.EMPTY);
        StarWallet.use(player, stack, star);
        check(star.getStoredEmc(replacement) == before - price * 4 && star.getStoredEmc(stack) == 0,
                "replacement returned escrow once and revoked lost seal");
        player.setShiftKeyDown(false);
    }

    private static void lend(ServerPlayer friend) {
        friend.setShiftKeyDown(true);
        friend.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PAPER));
        Alchemy.account(friend).addKnowledge(new ItemStack(Items.COBBLESTONE));
        check(MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, friend)), "loan accepted");
    }

    public static void dispatchHeat(ServerPlayer operator, ServerPlayer courier, BlockPos pos, Runnable launch) {
        player = operator;
        level = operator.serverLevel();
        EquivalenceProgress.discover(player);
        var profile = AuramAdapt.profile(player);
        profile.skill(SKILL).addKnowledge(30);
        smelt(pos);
        check(profile.learn(Perk.HEAT.id, 1, LearnOptions.paying().quietly()).succeeded(), "Heat Sink I");
        check(profile.learn(Perk.HEAT.id, 2, LearnOptions.paying().quietly()).succeeded(), "Heat Sink II");
        var source = pos.south();
        var machine = condense(source);
        var heat = ((ThermalEmcMachine) machine).auram$machineHeat().thermals();
        var initial = heat.heatUnits();
        var units = BigInteger.valueOf(2000);
        int ticks = initial.divide(units).intValueExact();
        check(ticks >= 20 && ticks < HeatReservoir.CAPACITY, "paid launch heat: " + initial + " units, " + ticks + " ticks");
        var remaining = initial.remainder(units);
        var machineEmc = machine.getStoredEmc();
        var input = machine.getInput().serializeNBT();
        var output = machine.getOutput().serializeNBT();
        var operatorEmc = Alchemy.account(operator).getEmc();
        var courierEmc = Alchemy.account(courier).getEmc();
        var full = item("thermal:fluid_reservoir");
        HeatReservoir.set(full, HeatReservoir.CAPACITY);
        hold(new ItemStack(Items.BLAZE_ROD), full);
        check(TechPlaytest.sneakUse(operator, source, Direction.UP) && heat.heatUnits().equals(initial)
                && HeatReservoir.stored(full) == HeatReservoir.CAPACITY, "full reservoir leaves heat intact");
        var tank = item("thermal:fluid_reservoir");
        operator.setItemInHand(InteractionHand.OFF_HAND, tank);
        check(TechPlaytest.sneakUse(operator, source, Direction.UP) && HeatReservoir.stored(tank) == ticks
                && heat.heatUnits().equals(remaining), "one transfer from EMC: remainder " + remaining);
        check(TechPlaytest.sneakUse(operator, source, Direction.UP) && HeatReservoir.stored(tank) == ticks
                && heat.heatUnits().equals(remaining), "charged reservoir cannot return heat to its source");
        var parcel = operator.drop(tank.split(1), false);
        check(parcel != null && operator.getOffhandItem().isEmpty(), "operator relinquishes charged reservoir");
        var expected = parcel.getItem().copy();
        parcel.setNoPickUpDelay();
        parcel.playerTouch(courier);
        var inventory = courier.getInventory();
        int slot = inventory.findSlotMatchingItem(expected);
        check(parcel.isRemoved() && slot >= 0, "courier picked up the charged reservoir");
        courier.setItemInHand(InteractionHand.OFF_HAND, inventory.removeItemNoUpdate(slot));
        launch.run();
        operator.setItemInHand(InteractionHand.OFF_HAND, courier.getOffhandItem().split(1));
        check(TechPlaytest.sneakUse(operator, source, Direction.UP) && heat.heatUnits().equals(remaining)
                && HeatReservoir.stored(operator.getOffhandItem()) == 0, "spent reservoir cannot refill from the same burn");
        check(machineEmc == machine.getStoredEmc() && input.equals(machine.getInput().serializeNBT())
                && output.equals(machine.getOutput().serializeNBT()) && operatorEmc.equals(Alchemy.account(operator).getEmc())
                && courierEmc.equals(Alchemy.account(courier).getEmc()), "launch preserves condenser inventory and EMC: machine="
                + machineEmc + " operator=" + operatorEmc + " courier=" + courierEmc);
    }

    private static DMFurnaceBlockEntity smelt(BlockPos pos) {
        place("dm_furnace", pos);
        var furnace = (DMFurnaceBlockEntity) level.getBlockEntity(pos);
        furnace.getInput().insertItem(0, new ItemStack(Items.COBBLESTONE), false);
        furnace.getFuel().insertItem(0, new ItemStack(Items.COAL), false);
        for (int tick = 0; tick < 100 && !EquivalenceProgress.has(player, "furnace/smelt"); tick++) {
            DMFurnaceBlockEntity.tickServer(level, pos, furnace.getBlockState(), furnace);
        }
        return furnace;
    }

    private static CondenserBlockEntity condense(BlockPos source) {
        place("condenser_mk1", source);
        var machine = (CondenserBlockEntity) level.getBlockEntity(source);
        var material = new ItemStack(MATERIAL);
        player.containerMenu.setCarried(material);
        check(machine.attemptCondenserSet(player), "native condenser target");
        player.containerMenu.setCarried(ItemStack.EMPTY);
        check(machine.getInput().insertItem(0, new ItemStack(Items.DIAMOND), false).isEmpty(), "diamond accepted");
        for (int tick = 0; tick < 8; tick++) CondenserBlockEntity.tickServer(level, source, machine.getBlockState(), machine);
        check(!machine.getInput().getStackInSlot(0).is(Items.DIAMOND) && machine.getStoredEmc() > 0, "diamond consumed by condenser");
        return machine;
    }

    private static void machines() {
        var pos = BASE.east(3);
        var furnace = smelt(pos);
        var source = pos.south();
        var machine = condense(source);
        var thermal = ((ThermalEmcMachine) machine).auram$machineHeat().thermals();
        check(thermal.heatUnits().signum() > 0, "paid condenser generated heat");
        thermal.restore(BigInteger.valueOf(20000), 5, 0, false);
        furnace.furnaceBurnTime = 0;
        hold(new ItemStack(Items.BLAZE_ROD), ItemStack.EMPTY);
        player.setPos(Vec3.atBottomCenterOf(source.north(2)));
        unlock(Perk.HEAT, () -> !TechPlaytest.sneakUse(player, source, Direction.UP)
                && furnace.furnaceBurnTime == 0 && thermal.heatUnits().intValueExact() == 20000);
        check(TechPlaytest.sneakUse(player, source, Direction.UP), "heat control");
        check(furnace.furnaceBurnTime == 10 && thermal.heatUnits().signum() == 0, "debit exactly 100 heat per tick");
        learn(Perk.HEAT, 2);
        thermal.restore(BigInteger.valueOf(8000), 0, 0, false);
        var tank = item("thermal:fluid_reservoir");
        hold(new ItemStack(Items.BLAZE_ROD), tank);
        HeatSink.use(player, source);
        check(HeatReservoir.stored(tank) == 4 && thermal.heatUnits().signum() == 0, "portable heat");
        HeatSink.use(player, pos);
        check(furnace.furnaceBurnTime == 14 && HeatReservoir.stored(tank) == 0, "portable unload");
        learn(Perk.HEAT, 3);
        hold(new ItemStack(Items.BLAZE_ROD), new ItemStack(Items.REDSTONE_TORCH));
        HeatSink.use(player, source);
        furnace.furnaceBurnTime = HeatReservoir.CAPACITY;
        long stored = machine.getStoredEmc();
        CondenserBlockEntity.tickServer(level, source, machine.getBlockState(), machine);
        check(stored == machine.getStoredEmc(), "full furnace cuts off condensing");
        furnace.furnaceBurnTime = 0;
        CondenserBlockEntity.tickServer(level, source, machine.getBlockState(), machine);
        check(stored > machine.getStoredEmc(), "cutoff resets");
        hold(new ItemStack(MATERIAL, 2), new ItemStack(Items.BRUSH));
        unlock(Perk.STEP, () -> !TechPlaytest.sneakUse(player, source, Direction.UP)
                && player.getMainHandItem().getCount() == 2);
        check(TechPlaytest.sneakUse(player, source, Direction.UP), "palette bound");
        player.setPos(Vec3.atBottomCenterOf(BASE.north(2)));
        var wall = BASE.west();
        var snapshot = BlockSnapshot.create(level.dimension(), level, wall);
        level.setBlockAndUpdate(wall, MATERIAL.defaultBlockState());
        MinecraftForge.EVENT_BUS.post(new BlockEvent.EntityPlaceEvent(snapshot, Blocks.STONE.defaultBlockState(), player));
        player.getMainHandItem().shrink(1);
        MatterPalette.refill(player);
        check(player.getMainHandItem().getCount() == 2, "refilled after placement");
        learn(Perk.STEP, 2);
        hold(new ItemStack(Items.BRUSH), ItemStack.EMPTY);
        MatterPalette.cycle(player);
        check(player.getOffhandItem().is(MATERIAL.asItem()), "draw without inventory");
        learn(Perk.STEP, 3);
        level.setBlockAndUpdate(wall, Blocks.IRON_BLOCK.defaultBlockState());
        int before = player.getInventory().countItem(Items.IRON_BLOCK);
        MatterPalette.paint(player, wall, Direction.NORTH);
        check(level.getBlockState(wall).is(MATERIAL) && player.getInventory().countItem(Items.IRON_BLOCK) == before + 1, "native output painted wall and reclaimed block");
    }

    private static void repair() {
        var tool = new ItemStack(Items.IRON_PICKAXE);
        tool.setDamageValue(5);
        hold(tool, item("repair_talisman"));
        try {
            var repair = RepairTalisman.class.getDeclaredMethod("repairAllItems", net.minecraft.world.entity.player.Player.class);
            repair.setAccessible(true);
            repair.invoke(null, player);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
        check(tool.getDamageValue() == 4, "one native repair");
        unlock(Perk.REPAIR, () -> {
            var ordinary = tool.copy();
            player.setItemInHand(InteractionHand.MAIN_HAND, ordinary);
            ordinary.hurtAndBreak(ordinary.getMaxDamage(), player, ignored -> {});
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            return ordinary.isEmpty();
        });
        tool.hurtAndBreak(tool.getMaxDamage(), player, ignored -> {});
        check(!tool.isEmpty() && tool.getDamageValue() == tool.getMaxDamage() - 1 && player.getMainHandItem().isEmpty(), "caught just before break");
        learn(Perk.REPAIR, 2);
        int slot = player.getInventory().items.indexOf(tool);
        player.getInventory().setItem(slot, ItemStack.EMPTY);
        tool.setDamageValue(0);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        var spare = new ItemStack(Items.IRON_PICKAXE);
        player.getInventory().setItem(15, spare);
        tool.hurtAndBreak(tool.getMaxDamage(), player, ignored -> {});
        check(player.getMainHandItem() == spare, "matching spare drawn");
        learn(Perk.REPAIR, 3);
        player.getInventory().setItem(11, new ItemStack(Items.IRON_PICKAXE));
        tool.setDamageValue(0);
        spare.hurtAndBreak(spare.getMaxDamage(), player, ignored -> {});
        check(player.getMainHandItem() == tool, "restored original preferred");
    }
}
