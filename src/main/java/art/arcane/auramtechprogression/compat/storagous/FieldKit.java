package art.arcane.auramtechprogression.compat.storagous;

import com.refinedmods.refinedstorage.api.network.INetwork;
import com.refinedmods.refinedstorage.api.network.node.INetworkNode;
import com.refinedmods.refinedstorage.api.network.security.Permission;
import com.refinedmods.refinedstorage.apiimpl.network.node.GridNetworkNode;
import com.refinedmods.refinedstorage.apiimpl.network.node.ImporterNetworkNode;
import com.refinedmods.refinedstorage.block.WirelessTransmitterBlock;
import com.refinedmods.refinedstorage.block.GridBlock;
import com.refinedmods.refinedstorage.block.ImporterBlock;
import com.refinedmods.refinedstorage.item.PatternItem;
import com.refinedmods.refinedstorage.item.WirelessGridItem;
import com.refinedmods.refinedstorage.util.NetworkUtils;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;

import java.util.Map;
import java.util.WeakHashMap;

import static art.arcane.auramtechprogression.compat.storagous.StoragousAdaptations.Perk.*;
import static art.arcane.auramtechprogression.compat.storagous.StoragousAdaptations.permits;

public final class FieldKit {
    private static final Map<ServerPlayer, FieldKit> KITS = new WeakHashMap<>();
    final SortingPouch pouch = new SortingPouch();
    final Wireless wireless = new Wireless();
    final Loadout loadout = new Loadout();
    final RainCheck order = new RainCheck();

    static void install() {
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST, FieldKit::use);
        bus.addListener(FieldKit::pickup);
        bus.addListener(FieldKit::tick);
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> clear(event.getEntity()));
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> clear(event.getEntity()));
        bus.addListener((PlayerEvent.Clone event) -> clear(event.getOriginal()));
    }

    private static void clear(net.minecraft.world.entity.player.Player actor) {
        if (!(actor instanceof ServerPlayer player)) return;
        var kit = KITS.remove(player);
        if (kit != null) kit.order.cancel();
    }

    static FieldKit get(ServerPlayer player) { return KITS.computeIfAbsent(player, ignored -> new FieldKit()); }
    static void tell(ServerPlayer player, String text) { player.sendSystemMessage(Component.literal(text)); }

    static boolean permitted(ServerPlayer player, BlockPos pos, boolean edit) {
        var level = player.serverLevel();
        return level.hasChunkAt(pos) && level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(player, pos)
                && (!ModList.get().isLoaded("ftbchunks") || Claims.allows(player, pos, edit));
    }

    private static final class Claims {
        static boolean allows(ServerPlayer player, BlockPos pos, boolean edit) {
            var api = FTBChunksAPI.api();
            return api.isManagerLoaded() && !api.getManager().shouldPreventInteraction(player, InteractionHand.MAIN_HAND,
                    pos, edit ? Protection.EDIT_BLOCK : Protection.INTERACT_BLOCK, null);
        }
    }

    static boolean access(ServerPlayer player, INetwork network, Permission... permissions) {
        if (network == null || !network.canRun() || !network.getSecurityManager().hasPermission(Permission.MODIFY, player)) return false;
        for (var permission : permissions) if (!network.getSecurityManager().hasPermission(permission, player)) return false;
        return true;
    }

    static INetworkNode node(ServerPlayer player, BlockPos pos) {
        return permitted(player, pos, false) ? NetworkUtils.getNodeFromBlockEntity(player.level().getBlockEntity(pos)) : null;
    }

    private static void use(PlayerInteractEvent.RightClickBlock event) {
        var actor = event.getEntity();
        var pos = event.getPos();
        if (!actor.isShiftKeyDown() || event.getHand() != InteractionHand.MAIN_HAND || !actor.canReach(pos, 0)
                || event.getUseBlock() == Event.Result.DENY || event.getUseItem() == Event.Result.DENY) return;
        var tool = actor.getOffhandItem();
        var sample = event.getItemStack();
        boolean grid = tool.getItem() instanceof WirelessGridItem;
        boolean pattern = tool.getItem() instanceof PatternItem;
        if (!grid && !pattern && !BuiltInRegistries.ITEM.getKey(tool.getItem()).equals(StoragousProgress.id("improved_processor"))) return;
        boolean trail = grid && (sample.is(Items.COMPASS) || sample.is(Items.FEATHER)
                || sample.getItem() instanceof BlockItem block && block.getBlock() instanceof WirelessTransmitterBlock);
        var target = actor.level().getBlockState(pos).getBlock();
        if (!trail && !(target instanceof GridBlock) && !(target instanceof ImporterBlock && !grid && !pattern && !sample.isEmpty())) return;
        if (actor instanceof ServerPlayer player) {
            var kit = get(player);
            if (trail && permits(player, RANGE, 1, pos, false)) kit.wireless.trail(player, sample);
            else {
                var node = node(player, pos);
                if (node == null || !node.isActive() || !access(player, node.getNetwork())) return;
                if (node instanceof ImporterNetworkNode importer && !pattern && !grid && permits(player, BUS, 1, pos, false)) {
                    kit.pouch.link(player, importer, sample);
                } else if (node instanceof GridNetworkNode terminal) {
                    if (pattern && permits(player, CRAFTER, 1, pos, false)) kit.order.use(player, terminal, sample);
                    else if (grid && permits(player, BATTERY, 1, pos, false)) kit.wireless.select(player, terminal.getNetwork(), sample);
                    else if (!pattern && !grid && permits(player, DISK, 1, pos, false)) kit.loadout.use(player, terminal.getNetwork(), event.getFace());
                    else return;
                } else return;
            }
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    public static void opened(ServerPlayer player, INetwork network, ItemStack grid) {
        StoragousProgress.work(player, "wireless/grid", 0, "wireless", 0, 0);
        var kit = KITS.get(player);
        if (kit != null && permits(player, BUS, 3, player.blockPosition(), false)) kit.pouch.dock(player, network, grid);
    }

    static void dock(ServerPlayer player, INetwork network, BlockPos pos) {
        var kit = KITS.get(player);
        if (kit != null && player.canReach(pos, 0) && permits(player, BUS, 1, pos, false)) kit.pouch.dock(player, network, ItemStack.EMPTY);
    }

    private static void pickup(PlayerEvent.ItemPickupEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var kit = KITS.get(player);
        if (kit == null) return;
        var stack = event.getStack();
        if (!kit.pouch.collect(player, stack)) kit.wireless.collect(player, stack);
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        var kit = KITS.get(player);
        if (kit == null) return;
        if (!player.isAlive()) { clear(player); return; }
        kit.order.tick(player);
        if (player.tickCount % 10 == 0) {
            kit.wireless.tick(player);
            kit.pouch.reconcile(player);
        }
    }
}
