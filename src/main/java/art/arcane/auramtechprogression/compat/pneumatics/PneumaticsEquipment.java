package art.arcane.auramtechprogression.compat.pneumatics;

import art.arcane.auram.compat.adapt.GameplaySkillXp;
import me.desht.pneumaticcraft.common.item.JackHammerItem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.function.BooleanSupplier;

public final class PneumaticsEquipment {
    private static final ThreadLocal<DrillResult> DRILL = new ThreadLocal<>();

    private PneumaticsEquipment() {}

    public static boolean drill(ServerPlayer player, BlockPos pos, BooleanSupplier original) {
        if (!GameplaySkillXp.eligible(player) || !(player.getMainHandItem().getItem() instanceof JackHammerItem)) {
            return original.getAsBoolean();
        }
        var previous = DRILL.get();
        var result = new DrillResult(player, pos.immutable());
        DRILL.set(result);
        try {
            boolean removed = original.getAsBoolean();
            if (result.paid && player.level().getBlockState(pos) != result.before) {
                PneumaticsProgress.work(player, "tools/drilled", 12, "jackhammer", 1, 30);
            }
            return removed;
        } finally {
            if (previous == null) DRILL.remove();
            else DRILL.set(previous);
        }
    }

    public static void drillPaid(Player player, BlockPos pos, int oldAir, int newAir) {
        var result = DRILL.get();
        if (result != null && result.player == player && pos.equals(result.pos) && newAir < oldAir) result.paid = true;
    }

    private static final class DrillResult {
        private final ServerPlayer player;
        private final BlockPos pos;
        private final net.minecraft.world.level.block.state.BlockState before;
        private boolean paid;

        private DrillResult(ServerPlayer player, BlockPos pos) {
            this.player = player;
            this.pos = pos;
            this.before = player.level().getBlockState(pos);
        }
    }
}
