package art.arcane.auramtechprogression.compat.psionic;

import art.arcane.adapt.api.player.LearnOptions;
import art.arcane.adapt.api.player.LearnResult;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.playtest.TechPlaytest;
import net.minecraft.world.item.Item;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import vazkii.psi.api.cad.ICAD;
import vazkii.psi.api.cad.ISocketable;
import vazkii.psi.api.exosuit.PsiArmorEvent;
import vazkii.psi.api.spell.*;
import vazkii.psi.common.block.BlockConjured;
import vazkii.psi.common.block.base.ModBlocks;
import vazkii.psi.common.core.handler.PlayerDataHandler;
import vazkii.psi.common.item.ItemCAD;
import vazkii.psi.common.item.armor.ItemPsimetalArmor;
import vazkii.psi.common.item.base.ModItems;
import vazkii.psi.common.item.tool.IPsimetalTool;
import vazkii.psi.common.spell.operator.entity.PieceOperatorEntityLook;
import vazkii.psi.common.spell.operator.entity.PieceOperatorEntityPosition;
import vazkii.psi.common.spell.operator.vector.PieceOperatorVectorRaycast;
import vazkii.psi.common.spell.selector.PieceSelectorCaster;
import vazkii.psi.common.spell.selector.PieceSelectorFocalPoint;
import vazkii.psi.common.spell.selector.PieceSelectorBlockBroken;
import vazkii.psi.common.spell.trick.block.PieceTrickConjureBlock;
import vazkii.psi.common.spell.trick.block.PieceTrickConjureLight;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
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

import static art.arcane.auramtechprogression.compat.psionic.PsionicAdaptations.Perk;

@Mod.EventBusSubscriber(modid = "auramtechprogression")
public final class PsionicFixture {
    private static final BlockPos BASE = TechPlaytest.site("Psionic");
    private static final Id SKILL = Id.parse("auram:psionic");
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
        if (!TechPlaytest.active("Psionic", event)) return;
        var server = event.getServer();
        if (server.getTickCount() < 10) return;
        try {
            if (player == null) {
                level = server.overworld();
                for (BlockPos pos : BlockPos.betweenClosed(BASE.offset(-4, -1, -4), BASE.offset(4, -1, 4))) {
                    level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
                }
                player = join("Psionic");
                neighbor = join("Observer");
                return;
            }
            var profile = AuramAdapt.profile(player);
            var position = Vec3.atBottomCenterOf(BASE.north(2));
            if (!TechPlaytest.ready(player, position) | !TechPlaytest.ready(neighbor, position)) return;
            PsionicProgress.discover(player);
            profile.skill(SKILL).addKnowledge(100);
            for (var perk : Perk.values()) {
                check(TechPlaytest.locked(player, SKILL, perk.id).status() == LearnResult.Status.CANCELLED,
                        perk + " locked without proof");
            }
            exercise();
            TechPlaytest.finish("Psionic", null);
            LogUtils.getLogger().info("PSIONIC PASS");
        } catch (Throwable failure) {
            LogUtils.getLogger().error("PSIONIC FAIL", failure);
            TechPlaytest.finish("Psionic", failure);
        }
    }

    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
        LogUtils.getLogger().info("PSIONIC OK {}", message);
    }

    private static void message(String expected) {
        check(MESSAGES.stream().anyMatch(text -> text.contains(expected)), "feedback: " + expected);
        MESSAGES.clear();
    }

    private static void learn(Perk perk, int rank) {
        var profile = AuramAdapt.profile(player);
        if (rank == 1) check(PsionicProgress.has(player, perk.proof) && !PsionicProgress.has(neighbor, perk.proof), perk + " personal");
        long before = profile.skill(SKILL).knowledge();
        int power = profile.power();
        var result = profile.learn(perk.id, rank, LearnOptions.paying().quietly());
        check(result.succeeded() && PsionicAdaptations.rank(player, perk) == rank
                && before - profile.skill(SKILL).knowledge() == (rank == 3 ? 4 : 3)
                && Math.abs(profile.power() - power) == (rank == 1 ? 1 : 0), perk + " " + rank + " paid " + result.status());
    }

    private static void unlock(Perk perk, java.util.function.BooleanSupplier stock) {
        TechPlaytest.unlock(player, perk.id, () -> learn(perk, 1), () -> PsionicAdaptations.rank(player, perk), stock);
    }

    private static ItemStack cad;
    private static PlayerDataHandler.PlayerData data;
    private static ItemStack basic;
    private static ItemStack memory;
    private static BlockPos eye;

    private static ItemStack bullet(Item item, boolean hit) {
        var spell = new Spell();
        spell.name = hit ? "Memory" : "Light";
        var pieces = hit ? List.of(new PieceSelectorBlockBroken(spell), new PieceTrickConjureBlock(spell))
                : List.of(new PieceSelectorFocalPoint(spell), new PieceOperatorEntityPosition(spell), new PieceTrickConjureLight(spell));
        int column = 3;
        for (SpellPiece piece : pieces) {
            spell.grid.gridData[column][4] = piece;
            piece.x = column++;
            piece.y = 4;
            piece.isInGrid = true;
            if (!piece.params.isEmpty()) piece.paramSides.put(piece.params.values().iterator().next(), SpellParam.Side.LEFT);
        }
        var bullet = new ItemStack(item);
        ISpellAcceptor.acceptor(bullet).setSpell(player, spell);
        return bullet;
    }

    private static void select(ItemStack socket, int slot, ItemStack bullet) {
        var sockets = ISocketable.socketable(socket);
        sockets.setBulletInSocket(slot, bullet);
        sockets.setSelectedSlot(slot);
        check(ISpellAcceptor.hasSpell(sockets.getSelectedBullet()), "socketed " + bullet.getHoverName().getString());
    }

    private static void use(Item item) {
        check(tryUse(item), "control " + item);
    }

    private static void unlockControl(Perk perk, Item item) {
        int psi = data.availablePsi;
        var previous = cad.copy();
        unlock(perk, () -> {
            MESSAGES.clear();
            return !tryUse(item) && MESSAGES.isEmpty()
                    && data.availablePsi == psi && ItemStack.matches(previous, cad);
        });
    }

    private static boolean tryUse(Item item) {
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
        player.setShiftKeyDown(true);
        boolean handled = MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND));
        player.setShiftKeyDown(false);
        return handled;
    }

    private static void cast() {
        check(ItemCAD.cast(level, player, data, PsiControls.selected(cad), cad, 40, 0, 0,
                context -> context.castFrom = InteractionHand.OFF_HAND).isPresent(), "native cast");
    }

    private static void previewRay() {
        var spell = new Spell();
        spell.name = "Ray";
        var ray = new PieceOperatorVectorRaycast(spell);
        var pieces = List.of(new PieceSelectorCaster(spell), new PieceOperatorEntityPosition(spell), ray,
                new PieceTrickConjureLight(spell), new PieceSelectorCaster(spell), new PieceOperatorEntityLook(spell));
        int index = 0;
        for (SpellPiece piece : pieces) {
            piece.x = index < 4 ? index + 2 : 4;
            piece.y = index < 4 ? 4 : index - 2;
            piece.isInGrid = true;
            spell.grid.gridData[piece.x][piece.y] = piece;
            if (!piece.params.isEmpty()) piece.paramSides.put(piece.params.values().iterator().next(),
                    index == 5 ? SpellParam.Side.TOP : SpellParam.Side.LEFT);
            index++;
        }
        ray.paramSides.put(ray.params.get("psi.spellparam.ray"), SpellParam.Side.TOP);
        player.setYRot(0);
        player.setYHeadRot(0);
        player.setXRot(0);
        var target = eye.south(4);
        level.setBlockAndUpdate(target, Blocks.STONE.defaultBlockState());
        var context = new SpellContext().setPlayer(player).setSpell(spell);
        var trace = GhostCast.trace(context, null);
        check(trace.failure() == null && trace.points().contains(Vec3.atLowerCornerOf(target))
                && level.getBlockState(target).is(Blocks.STONE), "real ray preview without edits: " + trace.steps());
        level.removeBlock(target, false);
        check(GhostCast.trace(context, null).miss(), "native ray misses after block removal");
    }

    private static void exercise() {
        cad = ItemCAD.makeCAD(new ItemStack(ModItems.cadAssemblyIvory), new ItemStack(ModItems.cadCoreHyperClocked),
                new ItemStack(ModItems.cadSocketLarge), new ItemStack(ModItems.cadBatteryUltradense));
        player.setItemInHand(InteractionHand.OFF_HAND, cad);
        data = PlayerDataHandler.get(player);
        PsionicProgress.assembled(player, cad);
        var device = (ICAD) cad.getItem();
        device.regenPsi(cad, 10000);
        basic = bullet(ModItems.spellBullet, false);
        memory = bullet(ModItems.spellBullet, true);
        select(cad, 0, basic);
        eye = BlockPos.containing(player.getEyePosition());
        int price = PsiControls.price(player, cad, basic);
        check(price > 1, "compiled at " + price);
        int before = device.getStoredPsi(cad);
        data.availablePsi = 1;
        cast();
        check(device.getStoredPsi(cad) == before - price + 1 && level.getBlockState(eye).is(ModBlocks.conjured), "full cost incl. battery");
        data.availablePsi = 5000;
        level.removeBlock(eye, false);
        unlockControl(Perk.FOCUS, Items.PAPER);
        use(Items.PAPER);
        message("would use");
        learn(Perk.FOCUS, 2);
        use(Items.BOOK);
        use(Items.FEATHER);
        message("1/3");
        learn(Perk.FOCUS, 3);
        TechPlaytest.unbindCompass(player);
        use(Items.COMPASS);
        message("Ghost target:");
        check(data.availablePsi == 5000 && level.isEmptyBlock(eye), "no live cast or debit");
        previewRay();
        unlockControl(Perk.RESERVE, Items.GUNPOWDER);
        before = device.getStoredPsi(cad);
        use(Items.GUNPOWDER);
        check(device.getStoredPsi(cad) == before - price, "reserve debited");
        use(Items.SNOWBALL);
        use(Items.SNOWBALL);
        check(device.getStoredPsi(cad) == before, "single refund");
        use(Items.GUNPOWDER);
        use(Items.FLINT);
        check(level.getBlockState(eye).is(ModBlocks.conjured) && data.availablePsi == 5000, "prepaid cast");
        level.removeBlock(eye, false);
        learn(Perk.RESERVE, 2);
        use(Items.GUNPOWDER);
        use(Items.REDSTONE);
        player.fallDistance = 5;
        EmergencyBullet.tick(player);
        check(level.getBlockState(eye).is(ModBlocks.conjured), "fall trigger");
        level.removeBlock(eye, false);
        player.fallDistance = 0;
        learn(Perk.RESERVE, 3);
        select(cad, 1, memory);
        use(Items.GUNPOWDER);
        select(cad, 0, basic);
        device.consumePsi(cad, device.getStoredPsi(cad));
        use(Items.REPEATER);
        message("Additional Psi needed");
        use(Items.FLINT);
        message("Reserve intact");
        check(level.isEmptyBlock(eye), "no unpaid fallback");
        device.regenPsi(cad, 500);
        use(Items.REPEATER);
        use(Items.FLINT);
        message("fired second");
        check(level.getBlockState(eye).is(ModBlocks.conjured), "missing target fallback");
        level.removeBlock(eye, false);
        geometry();
        tools();
        sensors();
        orbit();
    }

    private static void geometry() {
        player.setYRot(0);
        player.setXRot(10);
        cast();
        var cow = EntityType.COW.create(level);
        cow.setPos(Vec3.atBottomCenterOf(BASE.south(2)));
        level.addFreshEntity(cow);
        unlockControl(Perk.CONSTRUCT, Items.STICK);
        level.removeBlock(eye, false);
        cast();
        use(Items.STICK);
        message("Light follows");
        player.setXRot(0);
        var geometry = PsiControls.session(player).geometry;
        geometry.tick(player);
        var above = BlockPos.containing(cow.getX(), cow.getBoundingBox().maxY + 0.5, cow.getZ());
        check(level.isEmptyBlock(eye) && level.getBlockState(above).is(ModBlocks.conjured), "light followed creature");
        learn(Perk.CONSTRUCT, 2);
        var start = BASE.north().above();
        var context = PsiControls.context(player, cad, basic);
        PieceTrickConjureBlock.conjure(context, 80, start, level, ModBlocks.conjured.defaultBlockState().setValue(BlockConjured.SOLID, true));
        player.setYRot(-90);
        use(Items.PISTON);
        check(level.isEmptyBlock(start) && level.getBlockTicks().hasScheduledTick(start.east(), ModBlocks.conjured), "platform moved with expiry");
        learn(Perk.CONSTRUCT, 3);
        cow.setPos(Vec3.atBottomCenterOf(start.east().above(4)));
        player.setPos(Vec3.atBottomCenterOf(start.east().above()));
        use(Items.LEAD);
        geometry.tick(player);
        check(player.blockPosition().equals(start.east().above(2)) && level.getBlockState(start.east().above()).is(ModBlocks.conjured), "lift moved rider");
        cow.discard();
        player.setPos(Vec3.atBottomCenterOf(BASE.north(2)));
        player.setYRot(0);
    }

    private static void tap(ItemStack tool, BlockPos pos) {
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.LeftClickBlock(player, pos, Direction.UP));
        level.removeBlock(pos, false);
    }

    private static void tools() {
        var tool = new ItemStack(ModItems.psimetalPickaxe);
        select(tool, 0, basic);
        ((IPsimetalTool) tool.getItem()).castOnBlockBreak(tool, player);
        select(cad, 1, memory);
        tap(tool, BASE);
        unlockControl(Perk.REPAIR, Items.IRON_NUGGET);
        check(level.isEmptyBlock(BASE), "no free tool cast");
        tap(tool, BASE);
        int before = data.availablePsi;
        int cost = PsiControls.price(player, cad, memory);
        use(Items.IRON_NUGGET);
        check(level.getBlockState(BASE).is(ModBlocks.conjured) && data.availablePsi == before - cost, "target last hit");
        level.removeBlock(BASE, false);
        learn(Perk.REPAIR, 2);
        tap(tool, BASE.east(2));
        String line = BASE.toShortString() + " to " + BASE.east(2).toShortString();
        check(MESSAGES.stream().anyMatch(text -> text.contains(line)), "tool remembers both endpoints: " + line);
        MESSAGES.clear();
        learn(Perk.REPAIR, 3);
        before = data.availablePsi;
        use(Items.GOLD_NUGGET);
        check(data.availablePsi == before - 3 * cost && level.getBlockState(BASE.east()).is(ModBlocks.conjured), "paid line");
    }

    private static void sensors() {
        var armor = new ItemStack(ModItems.psimetalExosuitChestplate);
        select(armor, 0, basic);
        var suit = (ItemPsimetalArmor) armor.getItem();
        var hit = new PsiArmorEvent(player, PsiArmorEvent.DAMAGE, 1, neighbor);
        suit.onEvent(armor, hit);
        unlockControl(Perk.SENSOR, Items.CLOCK);
        suit.onEvent(armor, hit);
        use(Items.CLOCK);
        message("attacker: Observer");
        learn(Perk.SENSOR, 2);
        int before = data.availablePsi;
        use(Items.ARMOR_STAND);
        message("Dummy replay: 1.0 damage");
        check(data.availablePsi == before, "replay free");
        learn(Perk.SENSOR, 3);
        use(Items.TORCH);
        use(Items.TORCH);
        level.removeBlock(eye, false);
        suit.onEvent(armor, hit);
        check(level.isEmptyBlock(eye), "rejected lone trigger");
        player.setSecondsOnFire(1);
        suit.onEvent(armor, hit);
        check(level.getBlockState(eye).is(ModBlocks.conjured), "both sensors agree");
        player.clearFire();
        level.removeBlock(eye, false);
    }

    private static void orbit() {
        var loop = bullet(ModItems.loopSpellBullet, false);
        select(cad, 0, loop);
        cast();
        for (int pulse = 0; pulse < 2; pulse++) {
            level.removeBlock(eye, false);
            data.loopcastTime = 5;
            data.tick();
            check(level.getBlockState(eye).is(ModBlocks.conjured), "native pulse");
        }
        data.stopLoopcast();
        level.removeBlock(eye, false);
        unlockControl(Perk.LOOP, Items.BAMBOO);
        use(Items.BAMBOO);
        var point = PsiControls.aim(player);
        cast();
        check(level.isEmptyBlock(eye) && level.getBlockState(BlockPos.containing(point)).is(ModBlocks.conjured), "initial anchor");
        level.removeBlock(BlockPos.containing(point), false);
        data.loopcastTime = 5;
        data.tick();
        check(level.getBlockState(BlockPos.containing(point)).is(ModBlocks.conjured), "paid anchor pulse");
        learn(Perk.LOOP, 2);
        player.setYRot(90);
        use(Items.BAMBOO);
        var context = PsiControls.context(player, cad, loop).setLoopcastIndex(2);
        check(Orbit.anchor(context) && context.focalPoint.position().distanceTo(point) > 0.5, "path advanced");
        learn(Perk.LOOP, 3);
        var cart = new Minecart(level, player.getX() - 3, player.getY() + 1, player.getZ());
        level.addFreshEntity(cart);
        use(Items.RAIL);
        var seat = new Minecart(level, player.getX(), player.getY(), player.getZ());
        level.addFreshEntity(seat);
        player.startRiding(seat, true);
        cart.setPos(cart.position().add(1, 0, 0));
        check(Orbit.anchor(context) && context.focalPoint.position().distanceTo(cart.position()) < 0.001, "pulse followed cart");
        player.stopRiding();
        check(!Orbit.anchor(context), "stop after dismount");
        data.stopLoopcast();
    }
}
