package art.arcane.auramtechprogression.compat.nuclear;

import art.arcane.auram.atmos.compat.nuclear.NuclearcraftWeather;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import art.arcane.auramprogression.visibility.AdaptActions;
import art.arcane.auramprogression.visibility.AdaptActions.Offer;
import nc.radiation.WorldRadiation;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import static art.arcane.auramtechprogression.compat.nuclear.NuclearAdaptations.Perk.LINE;

final class SurveyLine {
    private static final String TAG = "auram:survey_line";
    private static final int MAX_MARKS = 32;
    private static final Map<ServerPlayer, Signal> CALLS = new WeakHashMap<>();
    private static final Map<ServerPlayer, Bearing> GUIDES = new WeakHashMap<>();
    private static final Map<ServerPlayer, Long> NEXT_CALL = new WeakHashMap<>();
    private record Signal(UUID caller, UUID invited, List<BlockPos> path, long expires) {}
    private record Bearing(List<BlockPos> path, int index, Signal signal) {}

    private SurveyLine() {}

    static void install() {
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(SurveyLine::commands);
        bus.addListener(SurveyLine::tick);
        bus.addListener(SurveyLine::leave);
        bus.addListener(SurveyLine::travel);
        AdaptActions.register("nuclear:line", player -> use(player, false), (player, phase) -> {
            if (phase == AdaptActions.Phase.START) use(player, true);
            return false;
        });
    }

    private static int rank(ServerPlayer player) {
        return NuclearAdaptations.rank(player, LINE);
    }

    private static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("surveyline")
                .then(Commands.literal("stop").executes(context -> {
                    stop(context.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("clear").executes(context -> {
                    var player = context.getSource().getPlayerOrException();
                    stop(player);
                    player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).remove(TAG);
                    player.sendSystemMessage(Component.literal("Survey Line cleared. Your torches stay in place."));
                    return 1;
                }))
                .then(Commands.literal("call").then(Commands.argument("rescuer", EntityArgument.player()).executes(context ->
                        call(context.getSource().getPlayerOrException(), EntityArgument.getPlayer(context, "rescuer")) ? 1 : 0)))
                .then(Commands.literal("rescue").then(Commands.argument("caller", EntityArgument.player()).executes(context ->
                        rescue(context.getSource().getPlayerOrException(), EntityArgument.getPlayer(context, "caller"))))));
    }

    private static void stop(ServerPlayer player) {
        CALLS.remove(player);
        GUIDES.remove(player);
    }

    private static void leave(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) stop(player);
    }

    private static void travel(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) stop(player);
    }

    private static boolean torch(ServerPlayer player, BlockPos pos) {
        var state = player.level().getBlockState(pos);
        return state.is(Blocks.REDSTONE_TORCH) || state.is(Blocks.REDSTONE_WALL_TORCH);
    }

    private static List<BlockPos> trail(ServerPlayer player) {
        var data = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(TAG);
        if (!data.getString("realm").equals(player.level().dimension().location().toString())) return List.of();
        return Arrays.stream(data.getLongArray("marks")).limit(MAX_MARKS).mapToObj(BlockPos::of).toList();
    }

    private static void mark(ServerPlayer player, List<BlockPos> previous, BlockPos pos) {
        stop(player);
        var marks = new ArrayList<>(previous);
        marks.add(pos);
        var data = new CompoundTag();
        data.putString("realm", player.level().dimension().location().toString());
        data.putLongArray("marks", marks.stream().mapToLong(BlockPos::asLong).toArray());
        var persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.put(TAG, data);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        player.displayClientMessage(Component.literal((previous.isEmpty() ? "Home beacon" : "Beacon " + marks.size())
                + " at " + pos.toShortString() + ". Use the compass away from a torch to head home."), true);
    }

    private static Offer use(ServerPlayer player, boolean apply) {
        var hand = player.getMainHandItem();
        if (!hand.is(Items.COMPASS) && !hand.is(Items.RECOVERY_COMPASS)) return null;
        int rank = rank(player);
        if (rank == 0) return null;
        var path = trail(player);
        if (hand.is(Items.RECOVERY_COMPASS)) {
            if (rank < 3 || path.isEmpty()) return null;
            if (CALLS.containsKey(player)) {
                if (apply) CALLS.remove(player);
                return new Offer("Cancel distress pulse", true);
            }
            if (apply) call(player, null);
            return new Offer("Call teammates for 2 minutes", player.level().getGameTime() >= NEXT_CALL.getOrDefault(player, 0L));
        }
        var pos = NuclearAccess.target(player);
        if (pos != null && torch(player, pos)) {
            if (!NuclearAccess.allows(player, LINE, pos, true)) return null;
            if (rank < 2) path = List.of();
            if (path.contains(pos)) return new Offer("Beacon " + (path.indexOf(pos) + 1) + " already marked", false);
            if (path.size() >= MAX_MARKS) return new Offer("32 beacons. Use /surveyline clear to start over.", false);
            if (apply) mark(player, path, pos);
            return new Offer(path.isEmpty() ? "Mark this torch as home" : "Add beacon " + (path.size() + 1), true);
        }
        if (GUIDES.containsKey(player)) {
            if (apply) GUIDES.remove(player);
            return new Offer("Stop following the signal", true);
        }
        if (path.isEmpty()) return null;
        if (apply) GUIDES.put(player, new Bearing(path, rank < 2 ? 0 : path.size() - 1, null));
        return new Offer("Follow the signal home", true);
    }

    private static boolean call(ServerPlayer player, ServerPlayer invited) {
        long now = player.level().getGameTime();
        if (rank(player) < 3 || !player.isAlive() || player.isSleeping() || !player.getMainHandItem().is(Items.RECOVERY_COMPASS)
                || now < NEXT_CALL.getOrDefault(player, 0L)) return false;
        var path = trail(player);
        if (path.isEmpty()) return false;
        var recipients = player.serverLevel().players().stream().filter(other -> other != player && other.isAlive()
                && GameplaySkillXp.eligible(other) && (invited == null ? player.isAlliedTo(other) : other == invited)).toList();
        if (recipients.isEmpty()) {
            player.sendSystemMessage(Component.literal("No teammates here. Hold a recovery compass and use /surveyline call <player>."));
            return false;
        }
        NEXT_CALL.put(player, now + 200);
        CALLS.put(player, new Signal(player.getUUID(), invited == null ? null : invited.getUUID(), path, now + 2400));
        var command = "/surveyline rescue " + player.getScoreboardName();
        for (var recipient : recipients) {
            recipient.sendSystemMessage(Component.literal(player.getScoreboardName() + " needs help. Follow their beacons for 2 minutes: " + command)
                    .withStyle(style -> style.withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))));
        }
        player.sendSystemMessage(Component.literal("Distress pulse sent. Use /surveyline stop to cancel."));
        return true;
    }

    private static boolean authorized(ServerPlayer player, ServerPlayer caller, Signal signal) {
        return caller != null && caller != player && caller.level() == player.level() && caller.isAlive()
                && signal != null && CALLS.get(caller) == signal && caller.level().getGameTime() < signal.expires
                && rank(caller) >= 3 && (signal.invited == null ? caller.isAlliedTo(player) : signal.invited.equals(player.getUUID()));
    }

    private static int rescue(ServerPlayer player, ServerPlayer caller) {
        var signal = CALLS.get(caller);
        if (!player.isAlive() || !GameplaySkillXp.eligible(player) || !authorized(player, caller, signal)) return 0;
        GUIDES.put(player, new Bearing(signal.path, 0, signal));
        player.sendSystemMessage(Component.literal("Following " + caller.getScoreboardName() + "'s trail. Use /surveyline stop to leave."));
        return 1;
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        var active = CALLS.get(player);
        if (active != null && (!player.isAlive() || active.expires <= player.level().getGameTime() || rank(player) < 3)) CALLS.remove(player);
        var bearing = GUIDES.get(player);
        if (bearing == null || player.tickCount % 10 != 0) return;
        var signal = bearing.signal;
        var caller = signal == null ? null : player.server.getPlayerList().getPlayer(signal.caller);
        if (!player.isAlive() || !GameplaySkillXp.eligible(player) || (signal == null
                ? rank(player) < (bearing.index == 0 ? 1 : 2) : !authorized(player, caller, signal))) {
            GUIDES.remove(player);
            player.displayClientMessage(Component.literal("Signal lost."), true);
            return;
        }
        boolean lastLeg = bearing.index == bearing.path.size();
        var pos = lastLeg ? caller.blockPosition() : bearing.path.get(bearing.index);
        boolean known = player.level().hasChunkAt(pos);
        if (known && !lastLeg && !torch(player, pos)) {
            player.displayClientMessage(Component.literal("Beacon missing at " + pos.toShortString() + ". Signal lost."), true);
            GUIDES.remove(player);
            return;
        }
        var offset = pos.getCenter().subtract(player.position());
        if (offset.lengthSqr() <= 9) {
            if (lastLeg || signal == null && bearing.index == 0) {
                GUIDES.remove(player);
                player.displayClientMessage(Component.literal(lastLeg ? "Rescuer in reach." : "Home beacon reached."), true);
            } else {
                GUIDES.put(player, new Bearing(bearing.path, bearing.index + (signal == null ? -1 : 1), signal));
            }
            player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, .4f, 1.2f);
            return;
        }
        double yaw = Math.toDegrees(Math.atan2(-offset.x, offset.z));
        double turn = Mth.wrapDegrees(yaw - player.getYRot());
        String steer = Math.abs(turn) < 10 ? "Ahead" : (turn > 0 ? "Right " : "Left ") + Math.round(Math.abs(turn)) + "°";
        var name = lastLeg ? caller.getScoreboardName() : bearing.index == 0 ? "Home" : "Beacon " + (bearing.index + 1);
        double rate = WorldRadiation.rate(player.serverLevel(), player.blockPosition());
        String danger = rate > NuclearcraftWeather.minimumHarmfulRate() ? " | Fallout here" : "";
        player.displayClientMessage(Component.literal(name + (known ? "" : " (last marked)") + " | " + steer + " | "
                + Math.round(offset.length()) + " m | " + pos.toShortString() + danger), true);
        Vec3 direction = offset.normalize();
        for (int step = 1; step <= 4; step++) {
            var point = player.getEyePosition().add(direction.scale(step * .65)).add(0, -.45, 0);
            player.serverLevel().sendParticles(player, signal == null ? ParticleTypes.END_ROD : ParticleTypes.FLAME,
                    true, point.x, point.y, point.z, 1, 0, 0, 0, 0);
        }
    }
}
