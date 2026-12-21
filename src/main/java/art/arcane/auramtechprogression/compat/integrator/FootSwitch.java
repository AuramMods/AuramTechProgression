package art.arcane.auramtechprogression.compat.integrator;

import art.arcane.auram.compat.adapt.GameplaySkillXp;
import art.arcane.auramtechprogression.compat.integrator.IntegratorAdaptations.Perk;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import org.cyclops.integrateddynamics.blockentity.BlockEntitySqueezer;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import java.util.WeakHashMap;

public final class FootSwitch {
    private static final String KEY = "auram.foot_switch";
    private static final Map<ServerPlayer, Integer> JUMPS = new WeakHashMap<>();

    static void teach(ServerPlayer player, BlockEntitySqueezer press, int rank, boolean clear) {
        var data = press.getPersistentData().getCompound(KEY);
        if (data.hasUUID("owner") && !data.getUUID("owner").equals(player.getUUID())) {
            IntegratorControls.say(player, "Someone else taught this Squeezer.");
            return;
        }
        if (clear) {
            press.getPersistentData().remove(KEY);
            IntegratorControls.say(player, "The comparator reads the press height again.");
        } else if (!data.hasUUID("owner")) {
            data.putUUID("owner", player.getUUID());
            press.getPersistentData().put(KEY, data);
            IntegratorControls.say(player, "Comparator ready. Jump for 5 or fall for 15.");
        } else if (rank >= 2) {
            if (data.getBoolean("recording") && !data.getString("code").isEmpty()) {
                data.putBoolean("recording", false);
                IntegratorControls.say(player, "Locked. Repeat your landings to send a pulse.");
            } else {
                data.putBoolean("recording", true);
                data.putString("code", "");
                data.putInt("index", 0);
                data.remove("until");
                IntegratorControls.say(player, "Recording. Land up to 8 times, then tap again to lock.");
            }
        } else {
            IntegratorControls.say(player, "Hold a stick in your off hand to clear this switch.");
        }
        changed(press);
    }

    static void jump(LivingEvent.LivingJumpEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) JUMPS.put(player, player.tickCount);
    }

    static void fall(LivingFallEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) || event.getDistance() < 0.5F
                || !GameplaySkillXp.eligible(player)) return;
        var level = player.serverLevel();
        var plate = player.blockPosition();
        if (!level.hasChunkAt(plate) || !level.getBlockState(plate).is(BlockTags.PRESSURE_PLATES)) return;
        var access = IntegratorAdaptations.access(player, Perk.FOOT);
        if (!access.test(plate)) return;
        var seen = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        queue.add(plate);
        seen.add(plate);
        while (!queue.isEmpty() && seen.size() <= 128) {
            var wire = queue.removeFirst();
            for (var side : Direction.Plane.HORIZONTAL) {
                var next = wire.relative(side);
                if (!seen.add(next) || !access.test(next)) continue;
                if (level.getBlockState(next).is(Blocks.REDSTONE_WIRE)) queue.add(next);
                else if (!wire.equals(plate) && level.getBlockEntity(next) instanceof BlockEntitySqueezer press) {
                    accept(player, press, plate);
                }
            }
        }
    }

    public static void landed(Player actor, BlockEntitySqueezer press) {
        if (actor instanceof ServerPlayer player && GameplaySkillXp.eligible(player)) accept(player, press, null);
    }

    private static void accept(ServerPlayer player, BlockEntitySqueezer press, BlockPos plate) {
        var data = press.getPersistentData().getCompound(KEY);
        int rank = active(press, data);
        if (rank == 0 || !IntegratorAdaptations.access(player, Perk.FOOT).test(press.getBlockPos())) return;
        boolean recording = data.getBoolean("recording");
        String code = data.getString("code");
        if (plate != null && (rank < 3 || recording || code.isEmpty() || !IntegratorAdaptations.access(player, Perk.FOOT).test(plate))) return;
        var jumped = JUMPS.get(player);
        boolean jump = jumped != null && player.tickCount - jumped <= 16;
        String step = jump ? "J" : "F";
        long now = player.level().getGameTime();
        if (recording && rank >= 2) {
            if (!data.getUUID("owner").equals(player.getUUID())) return;
            data.putString("code", code + step);
            if (code.length() == 7) data.putBoolean("recording", false);
            IntegratorControls.say(player, (jump ? "Jump" : "Fall") + " recorded. " + (code.length() == 7 ? "Locked." : code.length() + 1 + " of 8."));
        } else if (!code.isEmpty() && rank >= 2) {
            int index = data.hasUUID("actor") && data.getUUID("actor").equals(player.getUUID()) && now < data.getLong("deadline")
                    ? data.getInt("index") : 0;
            data.putUUID("actor", player.getUUID());
            data.putLong("deadline", now + 100);
            index = code.startsWith(step, index) ? index + 1 : 0;
            if (index == code.length()) {
                pulse(data, now, 15);
                index = 0;
            }
            data.putInt("index", index);
        } else {
            pulse(data, now, jump ? 5 : 15);
        }
        changed(press);
    }

    private static void pulse(CompoundTag data, long now, int strength) {
        data.putInt("strength", strength);
        data.putLong("until", now + 10);
    }

    private static int active(BlockEntitySqueezer press, CompoundTag data) {
        if (!data.hasUUID("owner") || !(press.getLevel() instanceof ServerLevel level)) return 0;
        var owner = level.getServer().getPlayerList().getPlayer(data.getUUID("owner"));
        return owner == null || owner.level() != level ? 0 : IntegratorControls.rank(owner, press.getBlockPos(), Perk.FOOT);
    }

    public static int signal(Level level, BlockPos pos, int original) {
        if (level.isClientSide() || !(level.getBlockEntity(pos) instanceof BlockEntitySqueezer press)) return original;
        var data = press.getPersistentData().getCompound(KEY);
        if (active(press, data) == 0) return original;
        return data.getLong("until") > level.getGameTime() ? data.getInt("strength") : 0;
    }

    public static void tick(BlockEntitySqueezer press) {
        if (!press.getPersistentData().contains(KEY)) return;
        var data = press.getPersistentData().getCompound(KEY);
        long now = press.getLevel().getGameTime();
        boolean expired = data.contains("until") && now >= data.getLong("until");
        if (!expired && now % 10 != 0) return;
        boolean enabled = active(press, data) > 0;
        if (expired || enabled != data.getBoolean("enabled")) {
            if (expired || !enabled) data.remove("until");
            data.putBoolean("enabled", enabled);
            changed(press);
        }
    }

    private static void changed(BlockEntitySqueezer press) {
        press.setChanged();
        press.getLevel().updateNeighbourForOutputSignal(press.getBlockPos(), press.getBlockState().getBlock());
    }
}
