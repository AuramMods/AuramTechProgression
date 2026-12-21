package art.arcane.auramtechprogression.compat.create.progression;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.crank.HandCrankBlock;
import com.simibubi.create.content.kinetics.crank.HandCrankBlockEntity;
import com.simibubi.create.content.kinetics.simpleRelays.ShaftBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.TickEvent;

import java.util.Map;
import java.util.WeakHashMap;

import static art.arcane.auramtechprogression.compat.create.progression.CreationistAdaptations.Perk.MILL;
import static art.arcane.auramtechprogression.compat.create.progression.Railhead.tell;

final class Kickstart {
    private static final String TURNS = "auram.kickstart.turns";
    private static final Map<ServerPlayer, Source> SOURCES = new WeakHashMap<>();
    private static final Map<ServerPlayer, Drive> DRIVES = new WeakHashMap<>();

    private record Source(KineticBlockEntity shaft, long expires) {}
    private record Drive(KineticBlockEntity shaft, HandCrankBlockEntity crank, KineticBlockEntity source,
                         boolean reverse, long expires) {}

    private Kickstart() {}

    static void use(ServerPlayer player, BlockEntity tile, int rank) {
        if (!(tile instanceof KineticBlockEntity kinetic) || CreationistProgress.owner(tile) != player) {
            tell(player, "Use a shaft or crank you own.");
            return;
        }
        var data = player.getPersistentData();
        int turns = data.getInt(TURNS);
        var level = player.serverLevel();
        long now = level.getGameTime();
        if (tile instanceof HandCrankBlockEntity crank) {
            if (!CreationistProgress.blockPath(crank).equals("hand_crank") || player.getCooldowns().isOnCooldown(Items.CLOCK)) return;
            if (turns >= 4 || crank.hasSource() || crank.inUse > 0 || player.getFoodData().getFoodLevel() == 0) {
                tell(player, turns >= 4 ? "Fully wound. Sneak-use the clock on a stopped shaft with a crank." : "Eat first and use an idle Hand Crank.");
                return;
            }
            crank.turn(false);
            if (crank.isRemoved() || crank.getSpeed() == 0) return;
            player.causeFoodExhaustion(1);
            player.getCooldowns().addCooldown(Items.CLOCK, 10);
            data.putInt(TURNS, turns + 1);
            tell(player, "Wound " + (turns + 1) + "/4 turns.");
            return;
        }
        boolean reverse = player.getMainHandItem().is(Items.LEVER);
        boolean link = player.getMainHandItem().is(Items.COMPASS);
        if (turns < 4 || reverse && rank < 2 || link && rank < 3 || DRIVES.containsKey(player)) {
            tell(player, "Wind four turns and finish any active handoff first. Reverse needs II, coupling needs III.");
            return;
        }
        KineticBlockEntity source = null;
        if (link) {
            Source selected = SOURCES.remove(player);
            if (selected == null || selected.expires < now || !running(player, selected.shaft, kinetic)) {
                if (kinetic.getSpeed() == 0) {
                    tell(player, "Select a running shaft first.");
                    return;
                }
                SOURCES.put(player, new Source(kinetic, now + 600));
                tell(player, "Sneak-use the compass on a shaft with a Hand Crank within 16 blocks and 30s.");
                return;
            }
            source = selected.shaft;
        }
        for (Direction face : Direction.values()) {
            BlockPos pos = tile.getBlockPos().relative(face);
            if (!Railhead.access(player, MILL, pos, false) || !(level.getBlockEntity(pos) instanceof HandCrankBlockEntity crank)
                    || !CreationistProgress.blockPath(crank).equals("hand_crank") || CreationistProgress.owner(crank) != player
                    || crank.getBlockState().getValue(HandCrankBlock.FACING) != face) continue;
            if (source != null) reverse = (source.getSpeed() < 0) != (face.getAxisDirection() == Direction.AxisDirection.NEGATIVE);
            if (crank.hasSource() || kinetic.getTheoreticalSpeed() != 0 && (source == null || crank.inUse <= 0 || crank.backwards != reverse)) continue;
            crank.turn(reverse);
            if (crank.isRemoved() || kinetic.getSpeed() == 0) continue;
            DRIVES.put(player, new Drive(kinetic, crank, source, reverse, now + (link ? 100 : 40)));
            data.remove(TURNS);
            tell(player, link ? "Coupled for 5s." : reverse ? "Reversing for 2s." : "Starting shaft for 2s.");
            return;
        }
        tell(player, "Fit your Hand Crank to the free end of a stopped shaft.");
    }

    private static boolean running(ServerPlayer player, KineticBlockEntity source, KineticBlockEntity shaft) {
        return source != shaft && source.getBlockState().getBlock() instanceof ShaftBlock && source.getSpeed() != 0
                && source.getBlockPos().closerThan(shaft.getBlockPos(), 16.01) && valid(player, source);
    }

    private static boolean valid(ServerPlayer player, KineticBlockEntity tile) {
        ServerLevel level = player.serverLevel();
        return tile.getLevel() == level && !tile.isRemoved() && Railhead.access(player, MILL, tile.getBlockPos(), false)
                && level.getBlockEntity(tile.getBlockPos()) == tile && CreationistProgress.owner(tile) == player;
    }

    static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        Drive drive = DRIVES.get(player);
        if (drive == null) return;
        int needed = drive.source != null ? 3 : drive.reverse ? 2 : 1;
        long left = drive.expires - player.level().getGameTime();
        if (left <= 0 || CreationistAdaptations.rank(player, MILL) < needed || !valid(player, drive.shaft)
                || !valid(player, drive.crank) || drive.crank.hasSource() || drive.crank.backwards != drive.reverse
                || drive.source != null && !running(player, drive.source, drive.shaft)) {
            DRIVES.remove(player);
            return;
        }
        drive.crank.inUse = (int) Math.min(10, left);
    }
}
