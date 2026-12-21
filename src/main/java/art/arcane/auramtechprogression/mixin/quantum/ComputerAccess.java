package art.arcane.auramtechprogression.mixin.quantum;

import com.acikek.qcraft.block.quantum_computer.QuantumComputer;
import com.acikek.qcraft.block.quantum_computer.QuantumComputerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = QuantumComputer.class, remap = false)
public interface ComputerAccess {
    @Invoker("status")
    static QuantumComputer.Status status(ServerLevel level, BlockPos pos) { throw new AssertionError(); }

    @Invoker("energize")
    static QuantumComputer.Status energize(ServerLevel level, QuantumComputerBlockEntity computer, ServerPlayer player) { throw new AssertionError(); }
}
