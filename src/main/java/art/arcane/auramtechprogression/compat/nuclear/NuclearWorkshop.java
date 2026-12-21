package art.arcane.auramtechprogression.compat.nuclear;

import art.arcane.auram.compat.adapt.GameplaySkillXp;
import art.arcane.auramtechprogression.mixin.nuclear.FluidProcessorMenuAccess;
import art.arcane.auramtechprogression.mixin.nuclear.ItemProcessorMenuAccess;
import art.arcane.auramtechprogression.mixin.nuclear.ScrubberMenuAccess;
import nc.multiblock.turbine.TurbineMenu;
import nc.multiblock.fission.SolidFissionMenu;
import nc.processor.FluidProcessorBlockEntity;
import nc.processor.ItemProcessorBlockEntity;
import nc.processor.NuclearFurnaceBlockEntity;
import nc.processor.NuclearFurnaceMenu;
import nc.processor.RadiationScrubber;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;

import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Supplier;

public final class NuclearWorkshop {
    private static final int SUPPLY_TICKS = 20 * 60 * 3;
    private static final WeakHashMap<BlockEntity, Supply> SUPPLIES = new WeakHashMap<>();

    private NuclearWorkshop() {}

    static void opened(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var menu = event.getContainer();
        if (menu instanceof SolidFissionMenu reactor && reactor.active() && !reactor.predicted()
                && reactor.outputRate() > 0 && reactor.hotAmount() > 0) {
            String variant = switch (reactor.variant()) {
                case SOLID -> "solid";
                case PEBBLE -> "pebble";
                case SALT -> "salt";
            };
            NuclearProgress.work(player, "inspect/" + variant, 19, "reactor_survey", 0, 0);
        } else if (menu instanceof TurbineMenu turbine && turbine.processing() && turbine.power() > 0) {
            NuclearProgress.work(player, "inspect/turbine", 20, "reactor_survey", 0, 0);
        }
    }

    public static Runnable observe(AbstractContainerMenu menu, ServerPlayer player) {
        if (!GameplaySkillXp.eligible(player)) return null;
        if (menu instanceof ItemProcessorMenuAccess access && access.auram$processor() != null && menu.stillValid(player)) {
            var processor = access.auram$processor();
            return observeInput(processor, player, () -> processor.inventory().getStackInSlot(0));
        }
        if (menu instanceof FluidProcessorMenuAccess access && access.auram$machine() != null && menu.stillValid(player)) {
            var processor = access.auram$machine();
            if (processor.inventory().getSlots() == 0) return null;
            return observeInput(processor, player, () -> processor.inventory().getStackInSlot(0));
        }
        if (menu instanceof ScrubberMenuAccess access && access.auram$scrubber() != null && menu.stillValid(player)) {
            var scrubber = access.auram$scrubber();
            return observeInput(scrubber, player, () -> scrubber.inventory().getStackInSlot(0));
        }
        if (menu instanceof NuclearFurnaceMenu && menu.slots.get(1).container instanceof NuclearFurnaceBlockEntity furnace
                && menu.stillValid(player)) {
            var input = observeInput(furnace, player, () -> furnace.getItem(1));
            int count = furnace.getItem(2).getCount();
            return () -> {
                input.run();
                if (furnace.getItem(2).getCount() < count && !NuclearProgress.has(player, "shop/furnace")) {
                    NuclearProgress.work(player, "shop/furnace", 14, "furnace", 0, 0);
                }
            };
        }
        return null;
    }

    private static Runnable observeInput(BlockEntity machine, ServerPlayer player, Supplier<ItemStack> slot) {
        var before = slot.get();
        int count = before.getCount();
        return () -> {
            var after = slot.get();
            if (after == before && after.getCount() == count) return;
            SUPPLIES.remove(machine);
            if (count == 0 && !after.isEmpty()) {
                SUPPLIES.put(machine, new Supply(player.getUUID(), after, machine.getLevel().getGameTime() + SUPPLY_TICKS));
            }
        };
    }

    private static ItemStack input(BlockEntity machine) {
        if (machine instanceof ItemProcessorBlockEntity item) return item.inventory().getStackInSlot(0);
        if (machine instanceof FluidProcessorBlockEntity fluid) return fluid.inventory().getStackInSlot(0);
        if (machine instanceof RadiationScrubber scrubber) return scrubber.inventory().getStackInSlot(0);
        if (machine instanceof NuclearFurnaceBlockEntity furnace) return furnace.getItem(1);
        return ItemStack.EMPTY;
    }

    private static ServerPlayer participant(BlockEntity machine, boolean loaded) {
        var claim = SUPPLIES.get(machine);
        if (claim == null) return null;
        var level = machine.getLevel();
        if (level == null || level.isClientSide() || machine.isRemoved() || (!claim.reserved && level.getGameTime() > claim.expires)) {
            SUPPLIES.remove(machine);
            return null;
        }
        if (loaded && !claim.reserved && (input(machine) != claim.stack || claim.stack.getCount() != claim.count)) {
            SUPPLIES.remove(machine);
            return null;
        }
        var player = level.getServer().getPlayerList().getPlayer(claim.player);
        return GameplaySkillXp.eligible(player) && player.level() == level
                && player.distanceToSqr(machine.getBlockPos().getCenter()) <= 256 ? player : null;
    }

    public static void running(BlockEntity machine) {
        var claim = SUPPLIES.get(machine);
        if (claim == null || claim.committed) return;
        var player = participant(machine, true);
        if (player == null) return;
        claim.committed = true;
        if (!NuclearProgress.has(player, "field/running")) {
            NuclearProgress.work(player, "field/running", 8, "scrubber_start", 0, 0);
        }
    }

    public static void paid(BlockEntity machine) {
        if (participant(machine, true) == null) return;
        var claim = SUPPLIES.get(machine);
        claim.committed = true;
        claim.expires = machine.getLevel().getGameTime() + SUPPLY_TICKS;
    }

    public static Runnable reserve(BlockEntity machine) {
        if (participant(machine, true) == null) return () -> {};
        var claim = SUPPLIES.get(machine);
        if (claim.reserved) return () -> {};
        return () -> {
            var remaining = input(machine);
            if (remaining.getCount() < claim.count) {
                claim.reserved = true;
                claim.remaining = remaining;
                claim.remainingCount = remaining.getCount();
            }
        };
    }

    public static int startBurn(NuclearFurnaceBlockEntity furnace, int duration) {
        var old = SUPPLIES.get(furnace);
        if (old == null || duration <= 0) return duration;
        if (old.reserved) SUPPLIES.remove(furnace);
        if (participant(furnace, true) != null) {
            old.committed = true;
            old.reserved = true;
            old.remaining = furnace.getItem(1);
            old.remainingCount = old.count - 1;
        }
        return duration;
    }

    public static void invalidate(BlockEntity machine) {
        SUPPLIES.remove(machine);
    }

    public static void completed(BlockEntity machine, String proof, int first, String category, int limit) {
        var claim = SUPPLIES.get(machine);
        if (claim == null || !claim.committed) return;
        var player = participant(machine, false);
        if (player != null) NuclearProgress.work(player, proof, first, category, 2, limit);
        var remaining = input(machine);
        boolean originalStock = claim.reserved
                ? remaining == claim.remaining && remaining.getCount() == claim.remainingCount
                : remaining.getCount() < claim.count && ItemStack.isSameItemSameTags(remaining, claim.stack);
        if (!remaining.isEmpty() && originalStock) {
            claim.stack = remaining;
            claim.count = remaining.getCount();
            claim.committed = false;
            claim.reserved = false;
            claim.remaining = ItemStack.EMPTY;
        } else {
            SUPPLIES.remove(machine);
        }
    }

    private static final class Supply {
        private final UUID player;
        private ItemStack stack;
        private long expires;
        private int count;
        private boolean committed;
        private boolean reserved;
        private ItemStack remaining = ItemStack.EMPTY;
        private int remainingCount;

        private Supply(UUID player, ItemStack stack, long expires) {
            this.player = player;
            this.stack = stack;
            this.expires = expires;
            this.count = stack.getCount();
        }
    }
}
