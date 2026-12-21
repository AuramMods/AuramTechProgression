package art.arcane.auramtechprogression.compat.enderio;

import art.arcane.auram.weather.OverworldWeather;
import art.arcane.auramtechprogression.compat.enderio.EnderAdaptations.Perk;
import com.enderio.enderio.content.machines.obelisks.weather.WeatherChangeRecipe;
import com.enderio.enderio.content.machines.obelisks.weather.WeatherObeliskBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

public final class ObeliskFront {
    private static final String LOCAL = "AuramLocalWeather";
    private record Mark(ServerLevel level, BlockPos pos, boolean wind) {}
    private static final Map<ServerPlayer, Mark> marks = new WeakHashMap<>();

    static void clear(ServerPlayer player) {
        marks.remove(player);
    }

    static boolean mark(ServerPlayer player, BlockPos pos, boolean wind) {
        if (EnderAdaptations.benefit(player, Perk.SKY) < (wind ? 3 : 2)
                || !EnderAdaptations.access(player, Perk.SKY, pos)) return false;
        marks.put(player, new Mark(player.serverLevel(), pos.immutable(), wind));
        EnderTools.say(player, (wind ? "Wind target: " : "Weather target: ") + pos.toShortString());
        return true;
    }

    static boolean tap(ServerPlayer player, WeatherObeliskBlockEntity machine) {
        if (EnderProgress.owner(machine) != player || !EnderAdaptations.access(player, Perk.SKY, machine.getBlockPos())) return false;
        if (local(machine)) {
            clearTarget(machine);
            EnderTools.say(player, "Local weather canceled. The next launch affects the world.");
            return true;
        }
        int rank = EnderTools.rank(player, machine, Perk.SKY);
        if (rank == 0) return false;
        var mark = marks.remove(player);
        var pos = machine.getBlockPos();
        if (player.level().dimension() != Level.OVERWORLD || !OverworldWeather.enabled(player.level())) {
            EnderTools.say(player, "Local weather needs the Overworld weather simulation.");
            return true;
        }
        if (mark != null && (mark.level != player.level() || rank < (mark.wind ? 3 : 2)
                || !pos.closerThan(mark.pos, 64) || !EnderAdaptations.access(player, Perk.SKY, mark.pos))) {
            EnderTools.say(player, "Mark a closer spot you can use.");
            return true;
        }
        var data = machine.getPersistentData();
        data.putLong(LOCAL, (mark == null ? pos : mark.pos).asLong());
        data.putInt(LOCAL + "Rank", mark == null ? 1 : mark.wind ? 3 : 2);
        data.putUUID(LOCAL + "Owner", player.getUUID());
        machine.setChanged();
        EnderTools.say(player, "The next rocket will change local weather for five minutes.");
        return true;
    }

    public static boolean local(BlockEntity machine) {
        return machine instanceof WeatherObeliskBlockEntity && machine.getPersistentData().contains(LOCAL);
    }

    public static void clearTarget(BlockEntity machine) {
        var data = machine.getPersistentData();
        data.remove(LOCAL);
        data.remove(LOCAL + "Rank");
        data.remove(LOCAL + "Owner");
        machine.setChanged();
    }

    public static int progress(BlockEntity machine, Object recipe) {
        if (!(machine instanceof WeatherObeliskBlockEntity obelisk) || !(recipe instanceof WeatherChangeRecipe weather)) return 0;
        var owner = EnderProgress.owner(machine);
        var data = machine.getPersistentData();
        var target = BlockPos.of(data.getLong(LOCAL));
        if (owner == null || !owner.getUUID().equals(data.getUUID(LOCAL + "Owner"))
                || EnderTools.rank(owner, machine, Perk.SKY) < data.getInt(LOCAL + "Rank")
                || !EnderAdaptations.access(owner, Perk.SKY, target) || !OverworldWeather.enabled(owner.level())
                || !owner.level().canSeeSky(machine.getBlockPos().above())
                || WeatherObeliskBlockEntity.ROCKET.getItemStack(obelisk).isEmpty()
                || !weather.matches(new WeatherChangeRecipe.Input(obelisk.getTank().getFluid()), owner.level())) return 0;
        return 1;
    }

    public static boolean launch(BlockEntity machine, Object recipe) {
        if (progress(machine, recipe) == 0) return false;
        var owner = EnderProgress.owner(machine);
        var data = machine.getPersistentData();
        var target = BlockPos.of(data.getLong(LOCAL));
        int rank = data.getInt(LOCAL + "Rank");
        var wind = rank == 3 ? Vec3.atCenterOf(target).subtract(Vec3.atCenterOf(machine.getBlockPos())).multiply(1, 0, 1).normalize() : Vec3.ZERO;
        var mode = ((WeatherChangeRecipe) recipe).mode();
        float change = switch (mode) {
            case CLEAR -> -1f;
            case RAIN -> 1f;
            case LIGHTNING -> 2f;
        };
        try {
            var anomaly = Class.forName("art.arcane.auram.weather.WeatherAnomaly");
            var create = anomaly.getDeclaredConstructor(int.class, int.class, int.class, long.class,
                    float.class, float.class, float.class, float.class);
            var add = OverworldWeather.class.getDeclaredMethod("addAnomaly", ServerPlayer.class, anomaly);
            create.setAccessible(true);
            add.setAccessible(true);
            return (boolean) add.invoke(null, owner, create.newInstance(target.getX() >> 4, target.getZ() >> 4,
                    rank == 1 ? 3 : 1, owner.level().getGameTime() + 6000, change, -change, (float) wind.x, (float) wind.z));
        } catch (ReflectiveOperationException | java.lang.reflect.InaccessibleObjectException unavailable) {
            if (owner.tickCount % 100 == 0) EnderTools.say(owner, "Local weather unavailable. Your rocket is still in the Obelisk.");
            return false;
        }
    }
}
