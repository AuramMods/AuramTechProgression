package art.arcane.auramtechprogression.compat.integrator;

import art.arcane.auramtechprogression.compat.integrator.IntegratorAdaptations.Perk;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import org.cyclops.integrateddynamics.api.item.IVariableFacade;
import org.cyclops.integrateddynamics.blockentity.BlockEntityMechanicalSqueezer;
import org.cyclops.integrateddynamics.core.blockentity.BlockEntityMechanicalMachine;
import org.cyclops.integrateddynamics.core.item.VariableFacadeHandlerRegistry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public final class BatchPromise {
    private static final String KEY = "auram.batch_promise";
    private static final List<Pulse> PULSES = new ArrayList<>();

    static void install() {
        VariableFacadeHandlerRegistry.getInstance().registerHandler(PromiseCard.HANDLER);
        MinecraftForge.EVENT_BUS.addListener(BatchPromise::tick);
        MinecraftForge.EVENT_BUS.addListener(BatchPromise::stop);
    }

    static void tap(ServerPlayer player, BlockEntity machine, IVariableFacade card, int rank) {
        var hand = player.getOffhandItem();
        var job = job(player);
        if (hand.is(Items.STICK)) {
            if (job.hasUUID("id")) {
                clear(player, job);
                IntegratorControls.say(player, "Job cancelled. Machines run normally.");
            }
            return;
        }
        if (hand.is(Items.REDSTONE_TORCH)) {
            var member = member(machine);
            if (rank == 3 && member != null && member.owner() == player && job.getBoolean("paused")) {
                job.remove("paused");
                IntegratorControls.say(player, "Restarted the unfinished machines. Finished machines will wait.");
            } else IntegratorControls.say(player, "Tap a paused machine after restoring power.");
            return;
        }
        if (card instanceof PromiseCard promise) {
            if (rank < 2 || !job.hasUUID("id") || !promise.job.equals(job.getUUID("id")) || !sameWorld(player, job)) {
                IntegratorControls.say(player, "Use your active Batch Promise card here at rank II or higher.");
                return;
            }
        } else {
            if (machine instanceof BlockEntityMechanicalSqueezer || hand.getCount() != 1) {
                IntegratorControls.say(player, "Start at a Drying Basin with one blank card.");
                return;
            }
            if (job.hasUUID("id")) {
                IntegratorControls.say(player, "Finish the current promise or tap with a stick to cancel it.");
                return;
            }
        }
        var positions = job.getLongArray("machines");
        if (positions.length >= 8 || booked(player, machine)) {
            IntegratorControls.say(player, "This machine is already booked or the job is full.");
            return;
        }
        if (positions.length == 0) {
            var id = UUID.randomUUID();
            player.setItemInHand(InteractionHand.OFF_HAND, PromiseCard.write(hand, id));
            job.putUUID("id", id);
            job.putString("world", player.level().dimension().location().toString());
            player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).put(KEY, job);
        }
        var binding = new CompoundTag();
        binding.putUUID("owner", player.getUUID());
        binding.putUUID("id", job.getUUID("id"));
        binding.putInt("slot", positions.length);
        machine.getPersistentData().put(KEY, binding);
        machine.setChanged();
        var next = Arrays.copyOf(positions, positions.length + 1);
        next[positions.length] = machine.getBlockPos().asLong();
        job.putLongArray("machines", next);
        IntegratorControls.say(player, "Batch Promise set for " + next.length + (next.length == 1 ? " machine." : " machines.")
                + " Put the card in a Display or Writer. Stay within 64 blocks.");
    }

    public static boolean canRun(BlockEntityMechanicalMachine<?, ?> machine, boolean allowed) {
        var member = member(machine);
        if (member == null || member.rank() < 3) return allowed;
        var job = member.job();
        if (member.done() || job.getBoolean("paused")) return false;
        if (!allowed && !machine.getLevel().hasNeighborSignal(machine.getBlockPos()) && machine.getCurrentRecipe().isPresent()) {
            job.putBoolean("paused", true);
            IntegratorControls.say(member.owner(), "Batch Promise lost power. Restore it, then tap with a redstone torch in your off hand.");
        }
        return allowed;
    }

    static void finished(BlockEntity machine) {
        var member = member(machine);
        if (member == null || member.done()) return;
        var job = member.job();
        int completed = job.getInt("done") | member.bit();
        job.putInt("done", completed);
        if (Integer.bitCount(completed) != job.getLongArray("machines").length) return;
        var owner = member.owner();
        if (!checkJob(owner)) return;
        var id = job.getUUID("id");
        clear(owner, job);
        PULSES.add(new Pulse(PromiseCard.fire(id), owner.getUUID(), owner.server.getTickCount() + 20));
        IntegratorControls.say(owner, "Batch Promise fired. All machines finished.");
    }

    private static CompoundTag job(ServerPlayer owner) {
        return owner.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(KEY);
    }

    static boolean checkJob(ServerPlayer owner) {
        var persisted = owner.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(KEY)) return false;
        var job = persisted.getCompound(KEY);
        var positions = job.getLongArray("machines");
        boolean valid = job.hasUUID("id") && sameWorld(owner, job) && positions.length > 0 && positions.length <= 8
                && IntegratorAdaptations.benefit(owner, Perk.PROMISE) >= (positions.length > 1 ? 2 : 1);
        if (valid) {
            var access = IntegratorAdaptations.access(owner, Perk.PROMISE);
            for (long packed : positions) {
                var pos = BlockPos.of(packed);
                var machine = owner.blockPosition().closerThan(pos, 64) && access.test(pos) ? owner.level().getBlockEntity(pos) : null;
                if (machine == null || !boundTo(machine, owner, job)) {
                    valid = false;
                    break;
                }
            }
        }
        if (valid) return true;
        clear(owner, job);
        IntegratorControls.say(owner, "Batch Promise cancelled. Keep the power enabled and stay near every machine you can use.");
        return false;
    }

    private static boolean boundTo(BlockEntity machine, ServerPlayer owner, CompoundTag job) {
        var binding = machine.getPersistentData().getCompound(KEY);
        return binding.hasUUID("id") && job.hasUUID("id") && binding.getUUID("id").equals(job.getUUID("id"))
                && binding.hasUUID("owner") && binding.getUUID("owner").equals(owner.getUUID());
    }

    private static boolean sameWorld(ServerPlayer owner, CompoundTag job) {
        return owner.level().dimension().location().toString().equals(job.getString("world"));
    }

    private static boolean booked(ServerPlayer player, BlockEntity machine) {
        var binding = machine.getPersistentData().getCompound(KEY);
        if (!binding.hasUUID("owner") || !binding.hasUUID("id")) return false;
        var owner = player.server.getPlayerList().getPlayer(binding.getUUID("owner"));
        if (owner == null) return true;
        return boundTo(machine, owner, job(owner));
    }

    private static Member member(BlockEntity machine) {
        if (!machine.getPersistentData().contains(KEY) || machine.isRemoved() || !(machine.getLevel() instanceof ServerLevel level)) return null;
        var binding = machine.getPersistentData().getCompound(KEY);
        if (!binding.hasUUID("owner") || !binding.hasUUID("id")) return null;
        var owner = level.getServer().getPlayerList().getPlayer(binding.getUUID("owner"));
        if (owner == null || owner.level() != level) return null;
        var job = job(owner);
        if (!boundTo(machine, owner, job) || !sameWorld(owner, job)) return null;
        int slot = binding.getInt("slot");
        var positions = job.getLongArray("machines");
        if (slot < 0 || slot >= positions.length || positions[slot] != machine.getBlockPos().asLong()) return null;
        int rank = IntegratorControls.rank(owner, machine.getBlockPos(), Perk.PROMISE);
        return rank < (positions.length > 1 ? 2 : 1) ? null : new Member(owner, job, rank, 1 << slot);
    }

    private static void clear(ServerPlayer owner, CompoundTag job) {
        owner.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).remove(KEY);
        if (!sameWorld(owner, job)) return;
        var access = IntegratorAdaptations.access(owner, Perk.PROMISE);
        for (long packed : job.getLongArray("machines")) {
            var pos = BlockPos.of(packed);
            if (!access.test(pos)) continue;
            var machine = owner.level().getBlockEntity(pos);
            if (machine != null && boundTo(machine, owner, job)) {
                machine.getPersistentData().remove(KEY);
                machine.setChanged();
            }
        }
    }

    private static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var server = event.getServer();
        PULSES.removeIf(pulse -> {
            var owner = server.getPlayerList().getPlayer(pulse.owner());
            if (server.getTickCount() < pulse.end() && owner != null && IntegratorAdaptations.benefit(owner, Perk.PROMISE) > 0) return false;
            pulse.signal().set(false);
            return true;
        });
    }

    private static void stop(ServerStoppedEvent event) {
        PULSES.forEach(pulse -> pulse.signal().set(false));
        PULSES.clear();
    }

    private record Member(ServerPlayer owner, CompoundTag job, int rank, int bit) {
        boolean done() { return (job.getInt("done") & bit) != 0; }
    }

    private record Pulse(PromiseCard.Signal signal, UUID owner, int end) {}
}
