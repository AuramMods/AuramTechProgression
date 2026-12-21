package art.arcane.auramtechprogression.compat.psionic;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;
import vazkii.psi.api.PsiAPI;
import vazkii.psi.api.cad.ICAD;
import vazkii.psi.api.cad.ISocketable;
import vazkii.psi.api.spell.EnumSpellStat;
import vazkii.psi.api.spell.ISpellAcceptor;
import vazkii.psi.api.spell.SpellCastEvent;
import vazkii.psi.api.spell.SpellContext;
import vazkii.psi.common.item.ItemCAD;
import vazkii.psi.common.item.armor.ItemPsimetalArmor;
import vazkii.psi.common.item.tool.IPsimetalTool;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;

import static art.arcane.auramtechprogression.compat.psionic.PsionicAdaptations.Perk.*;

final class PsiControls {
    private static final Map<ServerPlayer, PsiControls> SESSIONS = new WeakHashMap<>();
    private static final Map<Item, PsionicAdaptations.Perk> ACTIONS = Map.ofEntries(
            Map.entry(Items.PAPER, FOCUS), Map.entry(Items.BOOK, FOCUS), Map.entry(Items.FEATHER, FOCUS), Map.entry(Items.COMPASS, FOCUS),
            Map.entry(Items.GUNPOWDER, RESERVE), Map.entry(Items.REDSTONE, RESERVE), Map.entry(Items.REPEATER, RESERVE),
            Map.entry(Items.FLINT, RESERVE), Map.entry(Items.SNOWBALL, RESERVE), Map.entry(Items.STICK, CONSTRUCT),
            Map.entry(Items.PISTON, CONSTRUCT), Map.entry(Items.LEAD, CONSTRUCT), Map.entry(Items.IRON_NUGGET, REPAIR),
            Map.entry(Items.GOLD_NUGGET, REPAIR), Map.entry(Items.CLOCK, SENSOR), Map.entry(Items.ARMOR_STAND, SENSOR),
            Map.entry(Items.TORCH, SENSOR), Map.entry(Items.BAMBOO, LOOP), Map.entry(Items.STRING, LOOP), Map.entry(Items.RAIL, LOOP));

    final GhostCast ghost = new GhostCast();
    final EventHorizon sensors = new EventHorizon();
    final MovingGeometry geometry = new MovingGeometry();
    final ToolMemory memory = new ToolMemory();
    final Orbit orbit = new Orbit();
    boolean casting;
    boolean danger;

    static void install() {
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST, PsiControls::block);
        bus.addListener(EventPriority.LOWEST, PsiControls::air);
        bus.addListener(EventPriority.LOWEST, PsiControls::entity);
        bus.addListener(EventPriority.LOWEST, ToolMemory::hit);
        bus.addListener(EventPriority.HIGHEST, EventHorizon::require);
        bus.addListener(Orbit::start);
        bus.addListener(PsiControls::cast);
        bus.addListener(PsiControls::tick);
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> SESSIONS.remove(event.getEntity()));
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> SESSIONS.remove(event.getEntity()));
    }

    static PsiControls session(ServerPlayer player) {
        return SESSIONS.computeIfAbsent(player, ignored -> new PsiControls());
    }

    static void tell(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text));
    }

    static boolean permitted(ServerPlayer player, BlockPos pos, boolean edit) {
        var level = player.serverLevel();
        return level.isInWorldBounds(pos) && level.hasChunkAt(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.mayInteract(player, pos) && (!ModList.get().isLoaded("ftbchunks") || Claims.allows(player, pos, edit));
    }

    private static final class Claims {
        static boolean allows(ServerPlayer player, BlockPos pos, boolean edit) {
            var api = FTBChunksAPI.api();
            return api.isManagerLoaded() && !api.getManager().shouldPreventInteraction(player, InteractionHand.MAIN_HAND,
                    pos, edit ? Protection.EDIT_BLOCK : Protection.INTERACT_BLOCK, null);
        }
    }

    private static HitResult pick(ServerPlayer player, ClipContext.Block mode) {
        var from = player.getEyePosition();
        var to = from;
        for (int step = 1; step <= 24; step++) {
            var next = from.add(player.getLookAngle().scale(step));
            if (!player.level().hasChunksAt(BlockPos.containing(to), BlockPos.containing(next))) break;
            to = next;
        }
        return player.level().clip(new ClipContext(from, to, mode, ClipContext.Fluid.NONE, player));
    }

    static Vec3 aim(ServerPlayer player) {
        var hit = pick(player, ClipContext.Block.OUTLINE);
        return hit.getType() == HitResult.Type.MISS ? player.getEyePosition().add(player.getLookAngle().scale(8)) : hit.getLocation();
    }

    static Entity target(ServerPlayer player, Predicate<Entity> filter) {
        var from = player.getEyePosition();
        var to = pick(player, ClipContext.Block.COLLIDER).getLocation();
        var hit = ProjectileUtil.getEntityHitResult(player, from, to, player.getBoundingBox().expandTowards(to.subtract(from)).inflate(1),
                entity -> entity.isAlive() && !entity.isSpectator() && filter.test(entity), from.distanceToSqr(to));
        return hit == null ? null : hit.getEntity();
    }

    static ItemStack selected(ItemStack cad) {
        return ISocketable.isSocketable(cad) ? ISocketable.socketable(cad).getSelectedBullet() : ItemStack.EMPTY;
    }

    static SpellContext context(ServerPlayer player, ItemStack cad, ItemStack bullet) {
        if (cad.isEmpty() || !ISpellAcceptor.hasSpell(bullet)) return null;
        var context = new SpellContext().setPlayer(player).setSpell(ISpellAcceptor.acceptor(bullet).getSpell());
        context.castFrom = InteractionHand.OFF_HAND;
        return context.isValid() && context.cspell.metadata.evaluateAgainst(cad) ? context : null;
    }

    static int price(ServerPlayer player, ItemStack cad, ItemStack bullet) {
        if (!PsionicProgress.itemId(bullet).equals(PsionicProgress.itemId("spell_bullet"))) return 0;
        var context = context(player, cad, bullet);
        return context == null ? 0 : ItemCAD.getRealCost(cad, bullet, context.cspell.metadata.getStat(EnumSpellStat.COST));
    }

    private static void block(PlayerInteractEvent.RightClickBlock event) {
        if (event.getUseItem() != Event.Result.DENY && event.getUseBlock() != Event.Result.DENY) use(event);
    }

    private static void air(PlayerInteractEvent.RightClickItem event) { use(event); }
    private static void entity(PlayerInteractEvent.EntityInteract event) { use(event); }

    private static void use(PlayerInteractEvent event) {
        var actor = event.getEntity();
        if (!actor.isShiftKeyDown() || event.getHand() != InteractionHand.MAIN_HAND || !(actor.getOffhandItem().getItem() instanceof ICAD)) return;
        var item = event.getItemStack().getItem();
        var perk = ACTIONS.get(item);
        if (perk == null) return;
        if (actor instanceof ServerPlayer player) {
            var cad = PsiAPI.getPlayerCAD(player);
            int rank = PsionicAdaptations.rank(player, perk);
            if (cad.isEmpty() || rank == 0 && item != Items.SNOWBALL) return;
            var state = session(player);
            if (state.casting) return;
            switch (perk) {
                case FOCUS -> state.ghost.use(player, item, cad, rank);
                case RESERVE -> EmergencyBullet.use(player, item, cad, rank);
                case CONSTRUCT -> state.geometry.use(player, item, rank);
                case REPAIR -> state.memory.fire(player, cad, item == Items.GOLD_NUGGET);
                case SENSOR -> state.sensors.use(player, cad, item, rank);
                case LOOP -> state.orbit.use(player, item, rank);
            }
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    private static void cast(SpellCastEvent event) {
        if (!(event.player instanceof ServerPlayer player) || event.context == null || session(player).casting) return;
        var tool = event.context.tool.getItem();
        if (tool instanceof ItemPsimetalArmor armor) {
            PsionicProgress.work(player, "cast/sensor", 14, "casting", 0, 0);
            if (PsionicAdaptations.rank(player, SENSOR) > 0) session(player).sensors.record(player, armor, event);
        } else if (tool instanceof IPsimetalTool) PsionicProgress.work(player, "cast/tool", 14, "casting", 0, 0);
        else if (event.context.tool.isEmpty() && event.context.castFrom != null && player.getItemInHand(event.context.castFrom) == event.cad)
            PsionicProgress.work(player, "cast/manual", 14, "casting", 0, 0);
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || !player.isAlive()) return;
        var state = SESSIONS.get(player);
        if (state != null && player.tickCount % 4 == 0) state.geometry.tick(player);
        EmergencyBullet.tick(player);
    }
}
