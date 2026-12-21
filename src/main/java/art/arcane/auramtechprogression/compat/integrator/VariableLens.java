package art.arcane.auramtechprogression.compat.integrator;

import art.arcane.auramtechprogression.compat.integrator.IntegratorAdaptations.Perk;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerEvent;
import org.cyclops.integrateddynamics.api.item.IVariableFacade;
import org.cyclops.integrateddynamics.blockentity.BlockEntityMechanicalDryingBasin;
import org.cyclops.integrateddynamics.core.blockentity.BlockEntityMechanicalMachine;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public final class VariableLens {
    private static final Map<UUID, Pin> PINS = new HashMap<>();
    private static final Map<BlockEntityMechanicalMachine<?, ?>, Boolean> POWER = new WeakHashMap<>();
    private static final Map<BlockEntityMechanicalMachine<?, ?>, Boolean> OUTPUT = new WeakHashMap<>();

    public static void power(BlockEntityMechanicalMachine<?, ?> machine, boolean allowed) {
        if (!PINS.isEmpty()) POWER.put(machine, allowed);
    }

    public static void output(BlockEntityMechanicalMachine<?, ?> machine, boolean fits) {
        if (!PINS.isEmpty()) OUTPUT.put(machine, fits);
    }

    static void tap(ServerPlayer player, BlockEntityMechanicalMachine<?, ?> machine, IVariableFacade card, int rank) {
        var pin = PINS.get(player.getUUID());
        if (card == null) {
            if (rank < 3 || pin == null || pin.machine != machine) {
                IntegratorControls.say(player, "Pin a card here first. Reader travel needs rank III.");
                return;
            }
            var sample = pin.sample(player);
            if (sample == null || sample.reader() == null || !sample.failed()) {
                IntegratorControls.say(player, "Can't trace this failure to a single loaded Reader.");
                return;
            }
            jump(player, sample.reader());
            return;
        }
        if (pin != null) {
            remove(player);
            if (pin.machine == machine && pin.id == card.getId()) {
                IntegratorControls.say(player, "Unpinned the card.");
                return;
            }
        }
        var next = new Pin(machine, card.getId());
        if (next.sample(player) == null) {
            IntegratorControls.say(player, "Put this card in a Variable Store, Display or Writer on the machine's grid first.");
            return;
        }
        PINS.put(player.getUUID(), next);
        update(player);
    }

    static void update(ServerPlayer player) {
        var pin = PINS.get(player.getUUID());
        if (pin == null) return;
        var machine = pin.machine;
        var pos = machine.getBlockPos();
        int rank = IntegratorControls.rank(player, pos, Perk.LENS);
        if (rank == 0 || !player.isAlive() || machine.isRemoved() || machine.getLevel() != player.level()
                || player.level().getBlockEntity(pos) != machine || !player.blockPosition().closerThan(pos, 32)) {
            remove(player);
            return;
        }
        var sample = pin.sample(player);
        String reading = sample == null ? "No reading" : sample.result();
        if (reading.length() > 72) reading = reading.substring(0, 69) + "...";
        String label = "#" + pin.id + " = " + reading + (rank >= 2 ? " | " + reason(machine) : "");
        if (label.equals(pin.label)) return;
        boolean spawn = pin.label == null;
        pin.label = label;
        pin.marker.setCustomName(Component.literal(label));
        if (spawn) player.connection.send(new ClientboundAddEntityPacket(pin.marker));
        player.connection.send(new ClientboundSetEntityDataPacket(pin.marker.getId(), pin.marker.getEntityData().getNonDefaultValues()));
        if (spawn) IntegratorControls.say(player, "Pinned " + label);
    }

    private static String reason(BlockEntityMechanicalMachine<?, ?> machine) {
        var item = machine.getInventory().getItem(0);
        if (machine.getCurrentRecipe().isEmpty()) {
            if (machine instanceof BlockEntityMechanicalDryingBasin basin) {
                var fluid = basin.getTankInput().getFluid();
                if (fluid.isEmpty()) return "No input fluid";
                return "No recipe for " + fluid.getAmount() + " mB " + fluid.getDisplayName().getString()
                        + (item.isEmpty() ? " alone" : " with " + item.getHoverName().getString());
            }
            return item.isEmpty() ? "No input item" : "Can't squeeze " + item.getHoverName().getString();
        }
        if (machine.getLevel().hasNeighborSignal(machine.getBlockPos())) return "Stopped by redstone";
        if (Boolean.FALSE.equals(POWER.get(machine))) return "Needs " + machine.getEnergyConsumptionRate() + " FE per tick";
        if (machine.isSleeping() && Boolean.FALSE.equals(OUTPUT.get(machine))) return "Output slot or tank full";
        return "Progress " + Math.max(0, machine.getProgress()) + "/" + machine.getMaxProgress();
    }

    private static void jump(ServerPlayer player, BlockPos reader) {
        var level = player.serverLevel();
        var access = IntegratorAdaptations.access(player, Perk.LENS);
        if (!access.test(reader) || !player.blockPosition().closerThan(reader, 64) || player.isPassenger() || player.isSleeping()) {
            IntegratorControls.say(player, "You can't reach that Reader from here.");
            return;
        }
        for (var side : Direction.Plane.HORIZONTAL) {
            var feet = reader.relative(side);
            if (!access.test(feet) || !access.test(feet.above()) || !access.test(feet.below())) continue;
            var floor = level.getBlockState(feet.below());
            var point = Vec3.atBottomCenterOf(feet);
            if (!level.isEmptyBlock(feet) || !level.isEmptyBlock(feet.above()) || floor.is(Blocks.MAGMA_BLOCK)
                    || !floor.isCollisionShapeFullBlock(level, feet.below()) || !level.noCollision(player, player.getBoundingBox().move(point.subtract(player.position())))) continue;
            player.teleportTo(point.x, point.y, point.z);
            player.fallDistance = 0;
            IntegratorControls.say(player, "Reader at " + reader.toShortString());
            return;
        }
        IntegratorControls.say(player, "No safe space beside the Reader at " + reader.toShortString());
    }

    static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        PINS.remove(event.getEntity().getUUID());
    }

    private static void remove(ServerPlayer player) {
        var pin = PINS.remove(player.getUUID());
        if (pin != null) player.connection.send(new ClientboundRemoveEntitiesPacket(pin.marker.getId()));
    }

    private static final class Pin {
        private final BlockEntityMechanicalMachine<?, ?> machine;
        private final int id;
        private final ArmorStand marker;
        private String label;

        private Pin(BlockEntityMechanicalMachine<?, ?> machine, int id) {
            this.machine = machine;
            this.id = id;
            var pos = machine.getBlockPos();
            marker = new ArmorStand(machine.getLevel(), pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5);
            marker.setNoGravity(true);
            marker.setInvisible(true);
            marker.setCustomNameVisible(true);
            var state = marker.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            state.putBoolean("Marker", true);
            marker.load(state);
        }

        private CircuitReplay.Sample sample(ServerPlayer player) {
            return CircuitSurvey.sample(player, machine.getBlockPos(), Perk.LENS, id, null);
        }
    }
}
