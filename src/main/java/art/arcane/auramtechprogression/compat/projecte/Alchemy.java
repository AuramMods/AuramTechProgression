package art.arcane.auramtechprogression.compat.projecte;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.Protection;
import moze_intel.projecte.api.capabilities.IKnowledgeProvider;
import moze_intel.projecte.api.capabilities.PECapabilities;
import moze_intel.projecte.gameObjs.items.DiviningRod;
import moze_intel.projecte.gameObjs.items.KleinStar;
import moze_intel.projecte.utils.EMCHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;

import java.util.function.BooleanSupplier;

import static art.arcane.auramtechprogression.compat.projecte.EquivalenceAdaptations.Perk;

final class Alchemy {
    private Alchemy() {}

    static void install() {
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST, Alchemy::block);
        bus.addListener(EventPriority.LOWEST, Alchemy::air);
        bus.addListener(EventPriority.LOWEST, StarWallet::lend);
        bus.addListener(EventPriority.LOWEST, MatterBond::blast);
        bus.addListener(EventPriority.LOWEST, MatterPalette::placed);
        bus.addListener(Alchemy::tick);
    }

    static void tell(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text));
    }

    static IKnowledgeProvider account(ServerPlayer player) {
        return player.getCapability(PECapabilities.KNOWLEDGE_CAPABILITY).orElse(null);
    }

    static long price(ServerPlayer player, ItemStack stack) {
        var account = account(player);
        return stack.isEmpty() || stack.hasTag() || account == null || !account.hasKnowledge(stack) ? 0 : EMCHelper.getEmcValue(stack);
    }

    static String emc(long value) {
        return ModList.get().isLoaded("aurameconomy") ? HeatSink.format(value) : value + " EMC";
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

    static boolean ordinary(BlockState state) {
        var type = state.getBlock().getClass();
        return (type == Block.class || type == RotatedPillarBlock.class) && !state.hasBlockEntity()
                && state.getBlock().asItem() instanceof BlockItem item && item.getBlock() == state.getBlock();
    }

    static boolean replace(ServerPlayer player, BlockPos pos, BlockState from, BlockState to, BooleanSupplier pay) {
        var level = player.serverLevel();
        if (!ordinary(to) || from == to || !level.hasChunksAt(pos.offset(-1,-1,-1), pos.offset(1,1,1))
                || level.captureBlockSnapshots || level.restoringBlockSnapshots || !level.capturedBlockSnapshots.isEmpty()
                || level.getBlockState(pos) != from || from.hasBlockEntity() || from.getDestroySpeed(level, pos) < 0
                || !to.canSurvive(level, pos) || !level.isUnobstructed(to, pos, CollisionContext.empty())
                || !player.mayUseItemAt(pos, Direction.UP, new ItemStack(to.getBlock()))
                || !from.isAir() && MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, from, player))
                || level.getBlockState(pos) != from) return false;
        level.captureBlockSnapshots = true;
        try {
            if (!level.setBlock(pos, to, Block.UPDATE_ALL)) return false;
        } finally {
            level.captureBlockSnapshots = false;
        }
        var snapshot = level.capturedBlockSnapshots.remove(0);
        boolean paid = false;
        try {
            paid = !ForgeEventFactory.onBlockPlace(player, snapshot, Direction.UP) && level.getBlockState(pos) == to && pay.getAsBoolean();
        } finally {
            if (!paid) {
                level.restoringBlockSnapshots = true;
                try {
                    snapshot.restore(true, false);
                } finally {
                    level.restoringBlockSnapshots = false;
                }
            }
        }
        if (!paid) return false;
        to.onPlace(level, pos, from, false);
        level.markAndNotifyBlock(pos, level.getChunkAt(pos), from, to, snapshot.getFlag(), 512);
        return true;
    }

    private static int bondMode(ItemStack main, ItemStack off) {
        if (!BuiltInRegistries.ITEM.getKey(off.getItem()).equals(EquivalenceProgress.ICON)) return 0;
        return main.is(Items.PAPER) ? 1 : main.is(Items.BOOK) ? 2 : main.is(Items.MAP) ? 3 : 0;
    }

    private static void block(PlayerInteractEvent.RightClickBlock event) {
        var actor = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND || !actor.isShiftKeyDown() || !actor.canReach(event.getPos(), 0)
                || event.getUseItem() == Event.Result.DENY || event.getUseBlock() == Event.Result.DENY) return;
        var main = event.getItemStack();
        var off = actor.getOffhandItem();
        var pos = event.getPos();
        int mode = bondMode(main, off);
        Perk perk = mode > 0 ? Perk.LEDGER : main.getItem() instanceof DiviningRod && off.getItem() instanceof BlockItem ? Perk.DIVINING
                : main.is(Items.BLAZE_ROD) && ModList.get().isLoaded("aurameconomy") ? Perk.HEAT
                : main.is(Items.BRUSH) && off.getItem() instanceof BlockItem || off.is(Items.BRUSH) && main.getItem() instanceof BlockItem ? Perk.STEP : null;
        if (perk == null) return;
        if (actor instanceof ServerPlayer player) {
            if (!EquivalenceAdaptations.permits(player, perk, Math.max(mode, 1), pos, true)) return;
            switch (perk) {
                case LEDGER -> MatterBond.select(player, pos, mode);
                case DIVINING -> DivinersCut.trade(player, pos);
                case HEAT -> HeatSink.use(player, pos);
                case STEP -> {
                    if (main.is(Items.BRUSH)) MatterPalette.paint(player, pos, event.getFace());
                    else if (!MatterPalette.bind(player, pos)) return;
                }
                default -> { return; }
            }
        } else if (perk == Perk.STEP && off.is(Items.BRUSH) && !(actor.level().getBlockEntity(pos) instanceof moze_intel.projecte.gameObjs.block_entities.CondenserBlockEntity)) return;
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    private static void air(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getHand() != InteractionHand.MAIN_HAND) return;
        var main = event.getItemStack();
        int mode = bondMode(main, player.getOffhandItem());
        if (mode > 0 && (player.isShiftKeyDown() || EquivalenceAdaptations.rank(player, Perk.LEDGER) >= mode)) MatterBond.confirm(player, mode);
        else if (main.getItem() instanceof KleinStar star) StarWallet.use(player, main, star);
        else if (main.is(Items.PAPER) && !player.getOffhandItem().isEmpty()) {
            if (!StarWallet.borrow(player)) return;
        }
        else if (main.is(Items.BRUSH) && EquivalenceAdaptations.rank(player, Perk.STEP) >= 2) MatterPalette.cycle(player);
        else return;
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        MatterBond.restoreBlast(player);
        MatterPalette.refill(player);
    }
}
