package art.arcane.auramtechprogression.compat.pneumatics;

import art.arcane.auram.compat.adapt.GameplaySkillXp;
import me.desht.pneumaticcraft.common.block.entity.AssemblyControllerBlockEntity;
import me.desht.pneumaticcraft.common.block.entity.AssemblyIOUnitBlockEntity;
import me.desht.pneumaticcraft.common.block.entity.PressureChamberValveBlockEntity;
import me.desht.pneumaticcraft.common.drone.IDroneBase;
import me.desht.pneumaticcraft.common.entity.drone.DroneEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.items.IItemHandler;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.WeakHashMap;

public final class PneumaticsWorkshop {
    // Both robot arms and the tool head can take over a minute at stock speed.
    private static final int ASSEMBLY_OPERATOR_TICKS = 20 * 60 * 3;
    private static final WeakHashMap<ItemEntity, Toss> TOSSES = new WeakHashMap<>();
    private static final WeakHashMap<PressureChamberValveBlockEntity, ChamberInput> CHAMBERS = new WeakHashMap<>();
    private static final WeakHashMap<AssemblyControllerBlockEntity, AssemblyInput> ASSEMBLY = new WeakHashMap<>();
    private static final WeakHashMap<AssemblyIOUnitBlockEntity, AssemblyInput> EXPORTS = new WeakHashMap<>();

    private PneumaticsWorkshop() {}

    static void tossed(ItemTossEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player && GameplaySkillXp.eligible(player)) {
            TOSSES.put(event.getEntity(), new Toss(player.getUUID(), event.getEntity().getItem().copy()));
        }
    }

    public static void compressed(ItemEntity entity, net.minecraft.world.entity.Entity source, ItemStack input, ItemStack result) {
        if (!PneumaticsProgress.itemId("ingot_iron_compressed").equals(PneumaticsProgress.itemId(result))) return;
        var actor = source instanceof ServerPlayer player && GameplaySkillXp.eligible(player) ? player : tossedBy(entity, input);
        if (actor != null) PneumaticsProgress.work(actor, "air/explosion_iron", 12, "compression", 1, 18);
    }

    private static ServerPlayer tossedBy(ItemEntity entity, ItemStack observed) {
        var toss = TOSSES.get(entity);
        if (toss == null || !ItemStack.isSameItemSameTags(toss.stack, observed)
                || observed.getCount() > toss.stack.getCount()) return null;
        var server = entity.level().getServer();
        var player = server == null ? null : server.getPlayerList().getPlayer(toss.owner);
        return GameplaySkillXp.eligible(player) && player.level() == entity.level() ? player : null;
    }

    public static void acceptedChamberItem(PressureChamberValveBlockEntity valve, IItemHandler input, ItemEntity entity,
                                           List<ItemStack> before, int offeredCount, ItemStack remainder) {
        if (offeredCount <= remainder.getCount()) return;
        var actor = tossedBy(entity, entity.getItem());
        var previous = CHAMBERS.remove(valve);
        if (actor != null && (before.stream().allMatch(ItemStack::isEmpty)
                || previous != null && previous.owner.equals(actor.getUUID()) && matches(previous.stacks, before))) {
            CHAMBERS.put(valve, new ChamberInput(actor.getUUID(), snapshot(input)));
        }
    }

    public static void automatedChamberInput(PressureChamberValveBlockEntity valve) {
        CHAMBERS.remove(valve);
    }

    public static void chamberRecipe(PressureChamberValveBlockEntity valve, IItemHandler input, IItemHandler output, Runnable original) {
        var claim = CHAMBERS.get(valve);
        if (claim == null || !matches(claim.stacks, snapshot(input))) {
            CHAMBERS.remove(valve);
            original.run();
            return;
        }
        var before = snapshot(output);
        original.run();
        if (matches(claim.stacks, snapshot(input))) return;
        CHAMBERS.remove(valve);
        var actor = nearby(valve, claim.owner);
        if (actor == null) return;
        for (int slot = 0; slot < output.getSlots(); slot++) {
            var result = output.getStackInSlot(slot);
            if (!result.isEmpty() && (!ItemStack.isSameItemSameTags(before.get(slot), result)
                    || result.getCount() > before.get(slot).getCount())) {
                PneumaticsProgress.work(actor, "air/chamber_batch", 15, "compression", 2, 28);
                if (PneumaticsProgress.itemId("ingot_iron_compressed").equals(PneumaticsProgress.itemId(result))) {
                    PneumaticsProgress.work(actor, "air/chamber_iron", 8, "compression", 0, 0);
                }
                return;
            }
        }
    }

    public static void slottedProgram(ServerPlayer player, AssemblyControllerBlockEntity controller, ItemStack before, ItemStack after) {
        if (ItemStack.matches(before, after)) return;
        ASSEMBLY.remove(controller);
        if (!after.isEmpty()) ASSEMBLY.put(controller, new AssemblyInput(player.getUUID(), new WeakReference<>(controller),
                after, controller.getLevel().getGameTime() + ASSEMBLY_OPERATOR_TICKS));
    }

    public static void attachExport(AssemblyControllerBlockEntity controller, AssemblyIOUnitBlockEntity output) {
        var claim = ASSEMBLY.get(controller);
        if (claim == null) return;
        if (controller.getLevel().getGameTime() > claim.until
                || controller.getPrimaryInventory().getStackInSlot(0) != claim.program) {
            ASSEMBLY.remove(controller);
        } else if (output != null) {
            EXPORTS.put(output, claim);
        }
    }

    public static void assembled(AssemblyIOUnitBlockEntity output, ItemStack result) {
        var claim = EXPORTS.remove(output);
        if (claim == null || result.isEmpty()) return;
        var controller = claim.controller.get();
        if (controller == null || controller.isRemoved() || ASSEMBLY.get(controller) != claim
                || controller.getLevel().getGameTime() > claim.until
                || controller.getPrimaryInventory().getStackInSlot(0) != claim.program) return;
        var actor = nearby(controller, claim.owner);
        if (actor != null) {
            ASSEMBLY.remove(controller);
            PneumaticsProgress.work(actor, "circuit/assembled", 18, "assembly", 2, 25);
        }
    }

    public static void transferred(IDroneBase drone, String direction, int before, int after) {
        if (!(drone instanceof DroneEntity owned) || !(owned.getOwner() instanceof ServerPlayer player)
                || player.level() != owned.level() || before == after) return;
        PneumaticsProgress.work(player, "drone/" + direction, 16, "drone_logistics", 2, 24);
    }

    public static int itemCount(IItemHandler handler) {
        int count = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) count += handler.getStackInSlot(slot).getCount();
        return count;
    }

    public static List<ItemStack> snapshot(IItemHandler handler) {
        var stacks = new ArrayList<ItemStack>(handler.getSlots());
        for (int slot = 0; slot < handler.getSlots(); slot++) stacks.add(handler.getStackInSlot(slot).copy());
        return stacks;
    }

    private static boolean matches(List<ItemStack> previous, List<ItemStack> current) {
        if (previous.size() != current.size()) return false;
        for (int slot = 0; slot < previous.size(); slot++) {
            if (!ItemStack.matches(previous.get(slot), current.get(slot))) return false;
        }
        return true;
    }

    private static ServerPlayer nearby(BlockEntity block, UUID owner) {
        var level = block.getLevel();
        var server = level == null ? null : level.getServer();
        var player = server == null ? null : server.getPlayerList().getPlayer(owner);
        return GameplaySkillXp.eligible(player) && player.level() == level
                && player.distanceToSqr(block.getBlockPos().getCenter()) <= 256 ? player : null;
    }

    private record Toss(UUID owner, ItemStack stack) {}
    private record ChamberInput(UUID owner, List<ItemStack> stacks) {}
    private record AssemblyInput(UUID owner, WeakReference<AssemblyControllerBlockEntity> controller, ItemStack program, long until) {}
}
