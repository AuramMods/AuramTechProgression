package art.arcane.auramtechprogression.compat.nuclear;

import art.arcane.auramprogression.visibility.AdaptActions;
import art.arcane.auramtechprogression.compat.nuclear.NuclearAdaptations.Perk;
import art.arcane.auramtechprogression.mixin.nuclear.FissionPartAccess;
import com.mojang.logging.LogUtils;
import nc.init.NCFission;
import nc.multiblock.Cuboid;
import nc.multiblock.fission.FissionHighlights;
import nc.multiblock.fission.FissionPartBlock.Role;
import nc.multiblock.fission.SolidFissionController;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

final class ReactorBlueprint {
    private static final List<String> CONTROLLERS = List.of("solid_fission_controller", "pebble_fission_controller", "salt_fission_controller");
    private static final Map<ServerPlayer, Comparison> PREVIOUS = new WeakHashMap<>();
    private static final Map<ServerPlayer, Integer> NEXT = new WeakHashMap<>();
    private record Comparison(ResourceLocation fuel, long heat, long cooling, BlockPos origin, int expires) {}

    private ReactorBlueprint() {}

    static void install() {
        AdaptActions.register("nuclear:blueprint", ReactorBlueprint::offer, (player, phase) -> {
            var target = NuclearAccess.target(player);
            if (target != null) scan(player, target);
            return false;
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> PREVIOUS.remove(event.getEntity()));
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> PREVIOUS.remove(event.getEntity()));
    }

    static boolean crafted(ServerPlayer player) {
        return CONTROLLERS.stream().anyMatch(path -> NuclearProgress.has(player, "made/nuclearcraft:" + path));
    }

    static boolean controller(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem)) return false;
        var item = NuclearProgress.itemId(stack);
        return item.getNamespace().equals("nuclearcraft") && CONTROLLERS.contains(item.getPath());
    }

    private static Role role(BlockState state) {
        return state.getBlock() instanceof FissionPartAccess part ? part.auram$role() : null;
    }

    private static boolean connected(BlockState state) {
        var role = role(state);
        return role != null && role != Role.MODERATOR && role != Role.REFLECTOR;
    }

    private static AdaptActions.Offer offer(ServerPlayer player) {
        var hand = player.getMainHandItem();
        if (player.isUsingItem() || !hand.isEmpty() && !controller(hand)) return null;
        var pos = NuclearAccess.target(player);
        if (pos == null || !connected(player.level().getBlockState(pos))
                || hand.isEmpty() && !(player.level().getBlockEntity(pos) instanceof SolidFissionController)
                || NuclearAdaptations.rank(player, Perk.BLUEPRINT) < 1 || !NuclearAccess.allows(player, Perk.BLUEPRINT, pos, false)) return null;
        return new AdaptActions.Offer("Scan reactor layout", player.tickCount >= NEXT.getOrDefault(player, 0));
    }

    private static void scan(ServerPlayer player, BlockPos pos) {
        int rank = NuclearAdaptations.rank(player, Perk.BLUEPRINT);
        var level = player.serverLevel();
        NEXT.put(player, player.tickCount + 20);
        var bounds = Cuboid.findConnected(level, pos, NCFission.searchLength(), ReactorBlueprint::connected);
        if (bounds == null || !bounds.isLoaded(level)) {
            tell(player, "Load the whole shell. Maximum side: " + NCFission.searchLength() + " blocks.");
            return;
        }
        for (int chunkX = bounds.min().getX() >> 4; chunkX <= bounds.max().getX() >> 4; chunkX++) {
            for (int chunkZ = bounds.min().getZ() >> 4; chunkZ <= bounds.max().getZ() >> 4; chunkZ++) {
                var inside = new BlockPos(Math.max(bounds.min().getX(), chunkX << 4), pos.getY(), Math.max(bounds.min().getZ(), chunkZ << 4));
                if (!NuclearAccess.allows(player, Perk.BLUEPRINT, inside, false)) {
                    tell(player, "You need access to the whole reactor to scan it.");
                    return;
                }
            }
        }
        int min = NCFission.minSize() + 2;
        if (bounds.xLength() < min || bounds.yLength() < min || bounds.zLength() < min) {
            tell(player, "Build the frame first. Each side needs at least " + min + " blocks including casing.");
            return;
        }
        var missing = new ArrayList<BlockPos>();
        var cells = EnumSet.noneOf(Role.class);
        SolidFissionController reactor = null;
        int frames = 0;
        int walls = 0;
        for (BlockPos cursor : BlockPos.betweenClosed(bounds.min(), bounds.max())) {
            var kind = role(level.getBlockState(cursor));
            int axes = bounds.boundaryAxes(cursor);
            if (axes > 1 && kind != Role.CASING) {
                frames++;
                if (missing.size() < 128) missing.add(cursor.immutable());
            } else if (axes == 1) {
                if (kind == null || !connected(level.getBlockState(cursor))) {
                    walls++;
                    if (missing.size() < 128) missing.add(cursor.immutable());
                } else if (level.getBlockEntity(cursor) instanceof SolidFissionController found) reactor = found;
            } else if (axes == 0 && kind != null) cells.add(kind);
        }
        var type = player.getMainHandItem().getItem() instanceof BlockItem block ? role(block.getBlock().defaultBlockState()) : role(level.getBlockState(pos));
        var cell = type == Role.SALT_CONTROLLER ? Role.VESSEL : type == Role.PEBBLE_CONTROLLER ? Role.PEBBLE_CHAMBER : Role.CELL;
        var sink = type == Role.SALT_CONTROLLER ? Role.SALT_HEATER : type == Role.PEBBLE_CONTROLLER ? Role.PEBBLE_COOLER : Role.HEAT_SINK;
        var needs = new ArrayList<String>();
        if (frames > 0) needs.add(frames + " frame casing");
        if (walls > 0) needs.add(walls + " wall openings");
        if (reactor == null) needs.add("a controller on a face");
        if (!cells.contains(cell)) needs.add(cell == Role.CELL ? "a fuel cell" : cell == Role.VESSEL ? "a salt vessel" : "a pebble chamber");
        if (!cells.contains(sink)) needs.add(sink == Role.HEAT_SINK ? "a heat sink" : sink == Role.SALT_HEATER ? "a salt heater" : "a pebble cooler");
        if (reactor != null && (!NuclearAccess.allows(player, Perk.BLUEPRINT, reactor.getBlockPos(), false)
                || role(reactor.getBlockState()) != type)) {
            tell(player, "Aim an empty hand at a matching controller you can use.");
            return;
        }
        if (!needs.isEmpty()) tell(player, "Add or fix: " + String.join(", ", needs) + ".");
        FissionHighlights.send(player, missing);
        if (reactor == null || !reactor.assembled() || !bounds.equals(reactor.computerBounds())) {
            if (reactor != null) player.sendSystemMessage(reactor.validationMessage());
            return;
        }
        if (needs.isEmpty()) tell(player, "The reactor shell is complete.");
        if (rank < 2 || !cells.contains(cell)) return;
        try {
            var report = ReactorTrial.simulate(level, reactor, type, player.getOffhandItem());
            if (report == null) {
                tell(player, "Hold compatible fuel in your off hand, or leave it empty for a sample.");
                return;
            }
            FissionHighlights.send(player, report.paths().stream().limit(256).toList());
            tell(player, "Test fuel: " + report.fuel().getPath() + ". " + report.active() + " active cells. "
                    + (report.paths().isEmpty() ? "No live neutron paths." : "Neutron paths highlighted for 5 seconds."));
            if (!report.gaps().isEmpty()) tell(player, "Inactive coolers or hot cells: " + report.gaps().size() + ". Check "
                    + String.join("; ", report.gaps().stream().limit(4).map(BlockPos::toShortString).toList()) + ".");
            if (rank < 3) return;
            var before = PREVIOUS.put(player, new Comparison(report.fuel(), report.heat(), report.cooling(), reactor.getBlockPos(), player.tickCount + 6000));
            tell(player, "Dry run: " + report.heat() + " heat/t, " + report.cooling() + " cooling/t.");
            if (before != null && before.expires() > player.tickCount && before.fuel().equals(report.fuel())) {
                tell(player, "Compared with " + before.origin().toShortString() + ": " + String.format("%+d heat/t, %+d cooling/t.",
                        report.heat() - before.heat(), report.cooling() - before.cooling()));
            } else tell(player, "Scan another layout with this fuel within 5 minutes.");
        } catch (ReflectiveOperationException failure) {
            LogUtils.getLogger().error("NuclearCraft reactor simulation failed", failure);
            tell(player, "Dry run unavailable. Check the server log.");
        }
    }

    private static void tell(ServerPlayer player, String message) {
        player.sendSystemMessage(Component.literal(message));
    }
}
