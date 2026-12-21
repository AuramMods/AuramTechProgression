package art.arcane.auramtechprogression.compat.projectred;

import codechicken.multipart.api.part.MultiPart;
import codechicken.multipart.block.TileMultipart;
import mrtjp.projectred.core.RedstonePropagator;
import mrtjp.projectred.expansion.item.BatteryItem;
import mrtjp.projectred.transmission.part.BundledCablePart;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeverBlock;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import static art.arcane.auramtechprogression.compat.projectred.ElectricianAdaptations.Perk.CHARGE;
import static art.arcane.auramtechprogression.compat.projectred.ElectricianControls.tell;

public final class PocketRemote {
    private static final int COST = 10;
    private static final Map<ServerPlayer, PocketRemote> REMOTES = new WeakHashMap<>();
    private static final Map<BundledCablePart, Pulse> PULSES = new IdentityHashMap<>();
    private record Target(ResourceKey<Level> dimension, BlockPos pos, int slot, int color) {}
    private record Pulse(UUID owner, int color, long end) {}
    private record Step(Target target, int delay) {}

    private final List<Step> steps = new ArrayList<>();
    private Target target;
    private boolean recording;
    private long previous;
    private int playing = -1;
    private long next;

    private PocketRemote() {}

    static boolean battery(ItemStack stack) {
        return stack.getItem() instanceof BatteryItem;
    }

    static boolean link(ServerPlayer player, MultiPart part, BlockPos pos, int rank) {
        var remote = REMOTES.computeIfAbsent(player, ignored -> new PocketRemote());
        if (part instanceof BundledCablePart cable && player.getOffhandItem().getItem() instanceof DyeItem dye) {
            if (rank < 2) {
                tell(player, "Cable pulses need Pocket Remote II.");
                return true;
            }
            remote.target = new Target(player.level().dimension(), pos.immutable(), cable.getSide(), dye.getDyeColor().getId());
            tell(player, "Linked " + dye.getDyeColor().getName() + " at " + pos.toShortString());
        } else if (player.level().getBlockState(pos).getBlock() instanceof LeverBlock) {
            remote.target = new Target(player.level().dimension(), pos.immutable(), -1, -1);
            tell(player, "Lever linked at " + pos.toShortString());
        } else return false;
        return true;
    }

    static void use(ServerPlayer player, int rank) {
        var remote = REMOTES.computeIfAbsent(player, ignored -> new PocketRemote());
        var off = player.getOffhandItem();
        if (remote.playing >= 0) {
            remote.playing = -1;
            tell(player, "Playback stopped.");
        } else if (rank >= 3 && off.is(Items.BOOK)) {
            remote.recording = !remote.recording;
            if (remote.recording) remote.steps.clear();
            tell(player, remote.recording ? "Recording up to 16 actions." : "Saved " + remote.steps.size() + " actions.");
        } else if (rank >= 3 && off.is(Items.PAPER) && !remote.steps.isEmpty()) {
            remote.recording = false;
            remote.playing = 0;
            remote.next = player.level().getGameTime();
        } else if (remote.target == null || !fire(player, remote.target)) {
            tell(player, "Check link, permission, charge and range. Wait for the previous pulse to finish.");
        } else if (remote.recording && rank >= 3) {
            long now = player.level().getGameTime();
            remote.steps.add(new Step(remote.target, (int) Math.max(1, Math.min(100, now - remote.previous))));
            remote.previous = now;
            if (remote.steps.size() == 16) remote.recording = false;
            tell(player, "Recorded " + remote.steps.size() + "/16.");
        }
    }

    private static boolean fire(ServerPlayer player, Target target) {
        var level = player.serverLevel();
        var stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof BatteryItem battery) || stack.getCount() != 1 || battery.getStoredPower(stack) < COST
                || !target.dimension.equals(level.dimension()) || !target.pos.closerToCenterThan(player.position(), 64)
                || ElectricianAdaptations.at(player, CHARGE, target.pos) < (target.color < 0 ? 1 : 2)) return false;
        var state = level.getBlockState(target.pos);
        if (target.color < 0) {
            if (!(state.getBlock() instanceof LeverBlock lever)) return false;
            player.setItemInHand(InteractionHand.MAIN_HAND, battery.drawPower(stack, COST).getA());
            lever.pull(state, level, target.pos);
        } else {
            if (!(level.getBlockEntity(target.pos) instanceof TileMultipart tile)
                    || !(tile.getSlottedPart(target.slot) instanceof BundledCablePart cable) || PULSES.containsKey(cable)) return false;
            player.setItemInHand(InteractionHand.MAIN_HAND, battery.drawPower(stack, COST).getA());
            PULSES.put(cable, new Pulse(player.getUUID(), target.color, level.getGameTime() + 4));
            RedstonePropagator.propagateTo(cable, RedstonePropagator.FORCE);
        }
        return true;
    }

    public static void apply(BundledCablePart cable, byte[] signal) {
        if (!cable.hasTile() || cable.level().isClientSide) return;
        var pulse = PULSES.get(cable);
        if (pulse != null) signal[pulse.color] = (byte) 255;
    }

    static void tick(MinecraftServer server) {
        for (var cable : List.copyOf(PULSES.keySet())) {
            var pulse = PULSES.get(cable);
            var owner = server.getPlayerList().getPlayer(pulse.owner);
            if (owner != null && owner.level().getGameTime() < pulse.end && cable.hasTile() && cable.level() == owner.level()
                    && !cable.tile().isRemoved() && ElectricianAdaptations.at(owner, CHARGE, cable.pos()) >= 2) continue;
            PULSES.remove(cable);
            if (cable.hasTile() && !cable.tile().isRemoved() && cable.level().hasChunkAt(cable.pos())) {
                RedstonePropagator.propagateTo(cable, RedstonePropagator.FORCE);
            }
        }
        for (var player : server.getPlayerList().getPlayers()) {
            var remote = REMOTES.get(player);
            if (remote == null || remote.playing < 0) continue;
            long now = player.level().getGameTime();
            if (ElectricianAdaptations.rank(player, CHARGE) < 3 || !battery(player.getMainHandItem())) remote.playing = -1;
            else if (now >= remote.next) {
                if (!fire(player, remote.steps.get(remote.playing).target) || ++remote.playing >= remote.steps.size()) {
                    remote.playing = -1;
                    tell(player, "Playback stopped.");
                } else remote.next = now + remote.steps.get(remote.playing).delay;
            }
        }
    }
}
