package art.arcane.auramtechprogression.mixin.quantum;

import com.acikek.qcraft.world.QBlockTickListener;
import com.acikek.qcraft.world.state.location.QBlockLocation;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = QBlockTickListener.class, remap = false)
public interface ObservationAccess {
    @Invoker("canSee")
    static boolean visible(Player player, Vec3 between) { throw new AssertionError(); }

    @Invoker("poweredObserver")
    static Direction observer(ServerLevel level, QBlockLocation location) { throw new AssertionError(); }

    @Invoker("observeWorld")
    static void observe(ServerLevel level) { throw new AssertionError(); }
}
