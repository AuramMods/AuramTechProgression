package art.arcane.auramtechprogression.compat.draconicevolution;

import com.brandon3055.brandonscore.api.power.IOPStorage;
import com.brandon3055.draconicevolution.api.capability.DECapabilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;

import java.util.Comparator;
import java.util.UUID;

import static art.arcane.auramtechprogression.compat.draconicevolution.DraconicAdaptations.*;

final class Lifeline {
    private ItemStack linked;
    private long last;
    private BlockPos anchor;
    private Direction face;
    private UUID ally;
    private int mode;
    private long expires;

    void link(ServerPlayer player, ItemStack tool) {
        if (linked != tool) mode = 0;
        linked = tool;
        last = player.level().getGameTime();
    }

    boolean activeTool(ServerPlayer player) {
        return player.getMainHandItem() == linked && player.level().getGameTime() - last <= 1;
    }

    String use(ServerPlayer player, BlockPos pos, Direction side) {
        if (mode != 0) {
            mode = 0;
            return "Lifeline stopped.";
        }
        int rank = benefit(player, Perk.LINK);
        anchor = pos;
        face = side;
        expires = player.level().getGameTime() + 300;
        if (rank == 3 && player.getOffhandItem().is(Items.TORCH)) {
            mode = 3;
            return "Charging gear near this spot for 15 seconds.";
        }
        if (rank >= 2 && player.getOffhandItem().is(Items.REDSTONE)) {
            ServerPlayer target = player.serverLevel().players().stream().filter(other -> other != player && willing(player, other))
                    .min(Comparator.comparingDouble(other -> other.distanceToSqr(Vec3.atCenterOf(pos)))).orElse(null);
            if (target == null) return "Ask a nearby player to sneak within sight.";
            ally = target.getUUID();
            mode = 2;
            DraconicField.tell(target, "Stay crouched to receive power from " + player.getScoreboardName() + ".");
            return "Charging " + target.getScoreboardName() + " for 15 seconds.";
        }
        if (machine(player) == null) return null;
        mode = 1;
        return "Charging this machine for 15 seconds.";
    }

    private IEnergyStorage machine(ServerPlayer player) {
        var tile = player.level().getBlockEntity(anchor);
        if (tile == null) return null;
        return tile.getCapability(ForgeCapabilities.ENERGY, face).resolve().orElseGet(() ->
                tile.getCapability(DECapabilities.OP_STORAGE, face).resolve().orElse(null));
    }

    private boolean willing(ServerPlayer player, ServerPlayer target) {
        return target.isAlive() && !target.isSpectator() && target.isShiftKeyDown() && target.distanceToSqr(player) <= 144
                && player.hasLineOfSight(target) && access(player, Perk.LINK, target.blockPosition());
    }

    private void charge(ServerPlayer player, ServerPlayer target, IOPStorage source) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack gear = target.getItemBySlot(slot);
            if (gear == linked || gear.isEmpty()) continue;
            var receiver = gear.getCapability(ForgeCapabilities.ENERGY).resolve().orElseGet(() ->
                    gear.getCapability(DECapabilities.OP_STORAGE).resolve().orElse(null));
            if (send(player, source, receiver, target.getEyePosition())) return;
        }
    }

    private boolean send(ServerPlayer player, IOPStorage source, IEnergyStorage receiver, Vec3 dest) {
        if (receiver == null || !receiver.canReceive() || receiver == source) return false;
        int wanted = receiver.receiveEnergy((int) Math.min(2000, source.getOPStored()), true);
        if (wanted <= 0) return false;
        int paid = (int) source.modifyEnergyStored(-wanted);
        int delivered = receiver.receiveEnergy(paid, false);
        if (paid > delivered) source.modifyEnergyStored(paid - delivered);
        if (delivered > 0 && player.tickCount % 4 == 0) {
            for (int step = 1; step <= 8; step++) {
                Vec3 point = player.getEyePosition().lerp(dest, step / 8.0);
                player.serverLevel().sendParticles(ParticleTypes.ELECTRIC_SPARK, point.x, point.y, point.z, 1, 0, 0, 0, 0);
            }
        }
        return delivered > 0;
    }

    void tick(ServerPlayer player) {
        if (mode == 0) return;
        if (!activeTool(player) || player.level().getGameTime() >= expires || benefit(player, Perk.LINK) < mode
                || !access(player, Perk.LINK, anchor) || mode != 2 && player.distanceToSqr(Vec3.atCenterOf(anchor)) > 144) {
            mode = 0;
            return;
        }
        var source = linked.getCapability(DECapabilities.OP_STORAGE).resolve().orElse(null);
        if (source == null) mode = 0;
        else if (mode == 1) {
            var receiver = machine(player);
            if (receiver == null) mode = 0;
            else send(player, source, receiver, Vec3.atCenterOf(anchor));
        } else if (mode == 2) {
            if (player.level().getPlayerByUUID(ally) instanceof ServerPlayer target && willing(player, target)) charge(player, target, source);
            else mode = 0;
        } else {
            for (ServerPlayer target : player.serverLevel().players()) {
                if (target.distanceToSqr(Vec3.atCenterOf(anchor)) <= 36 && (target == player || willing(player, target))) charge(player, target, source);
            }
        }
    }
}
