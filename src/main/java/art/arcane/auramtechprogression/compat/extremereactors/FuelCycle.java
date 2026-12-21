package art.arcane.auramtechprogression.compat.extremereactors;

import art.arcane.auramtechprogression.compat.extremereactors.ExtremismAdaptations.Perk;
import art.arcane.auramtechprogression.compat.extremereactors.PlantControls.Link;
import it.zerono.mods.extremereactors.api.reactor.ReactantType;
import it.zerono.mods.extremereactors.gamecontent.multiblock.reactor.MultiblockReactor;
import it.zerono.mods.extremereactors.gamecontent.multiblock.reactor.part.ReactorSolidAccessPortEntity;
import it.zerono.mods.extremereactors.gamecontent.multiblock.reprocessor.MultiblockReprocessor;
import it.zerono.mods.zerocore.lib.data.IoDirection;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemHandlerHelper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

final class FuelCycle {
    private static final Map<ServerPlayer, FuelCycle> cycles = new WeakHashMap<>();
    private Link<MultiblockReactor> waste;
    private Link<MultiblockReprocessor> processor;
    private ChestBlockEntity overflow;
    private Direction face;
    private final List<Link<MultiblockReactor>> feeds = new ArrayList<>();

    private static boolean ingot(ItemStack stack, String type) {
        return stack.is(BuiltInRegistries.ITEM.get(ExtremismProgress.id(type + "_ingot")));
    }

    static boolean tap(ServerPlayer player, BlockEntity part, Direction face) {
        var hand = player.getMainHandItem();
        if (hand.is(Items.STICK) && ingot(player.getOffhandItem(), "cyanite") && cycles.containsKey(player)) {
            clear(player);
            PlantControls.say(player, "Fuel route cleared.");
            return true;
        }
        boolean cyanite = ingot(hand, "cyanite");
        if (!cyanite && !ingot(hand, "blutonium")) return false;
        int rank = ExtremismAdaptations.benefit(player, Perk.RECOVERY);
        if (rank == 0 || !PlantControls.permitted(player, part, Perk.RECOVERY)) return false;
        var machine = PlantControls.controller(part);
        var plan = cycles.computeIfAbsent(player, ignored -> new FuelCycle());
        if (cyanite && rank >= 2 && part instanceof ChestBlockEntity chest && single(chest)) {
            plan.overflow = chest;
            plan.face = face;
            PlantControls.say(player, "Excess Cyanite goes here.");
        } else if (machine == null || ExtremismProgress.operator(machine) != player) return false;
        else if (cyanite && machine instanceof MultiblockReprocessor reprocessor) {
            plan.processor = new Link<>(part, reprocessor);
            PlantControls.say(player, "Reprocessor marked.");
        } else if (machine instanceof MultiblockReactor reactor && part instanceof ReactorSolidAccessPortEntity port) {
            if (cyanite && port.getIoDirection().isOutput()) {
                plan.waste = new Link<>(part, reactor);
                PlantControls.say(player, "Cyanite output marked.");
            } else if (!cyanite && rank >= 3 && port.getIoDirection().isInput()) {
                if (plan.feeds.removeIf(link -> link.machine() == reactor)) PlantControls.say(player, "Fuel destination removed.");
                else if (plan.feeds.size() < 8) {
                    plan.feeds.add(new Link<>(part, reactor));
                    PlantControls.say(player, "Fuel destination marked.");
                } else PlantControls.say(player, "All eight fuel destinations are in use.");
            } else return false;
        } else return false;
        return true;
    }

    private static boolean single(ChestBlockEntity chest) {
        return chest.getBlockState().getOptionalValue(ChestBlock.TYPE).orElse(null) == ChestType.SINGLE;
    }

    static void clear(ServerPlayer player) {
        cycles.remove(player);
    }

    static void tick(ServerPlayer player) {
        var plan = cycles.get(player);
        if (plan == null) return;
        int rank = ExtremismAdaptations.benefit(player, Perk.RECOVERY);
        if (rank == 0 || plan.processor != null && plan.processor.rank(player, Perk.RECOVERY) == 0
                || plan.waste != null && plan.waste.rank(player, Perk.RECOVERY) == 0) {
            clear(player);
            return;
        }
        if (rank < 2 || !PlantControls.permitted(player, plan.overflow, Perk.RECOVERY) || !single(plan.overflow)) plan.overflow = null;
        plan.feeds.removeIf(link -> link.rank(player, Perk.RECOVERY) < 3 || !port(link).getIoDirection().isInput());
        if (plan.processor == null) return;
        var processor = plan.processor.machine();
        if (plan.waste != null && port(plan.waste).getIoDirection().isOutput()) {
            var source = port(plan.waste).getItemStackHandler(ReactantType.Waste);
            if (ingot(source.getStackInSlot(0), "cyanite")) {
                int sent = move(source, processor.getItemHandler(IoDirection.Input));
                int stored = plan.overflow == null ? 0 : move(source, plan.overflow.getCapability(ForgeCapabilities.ITEM_HANDLER, plan.face).orElse(null));
                if (sent + stored > 0) PlantControls.say(player, "Cyanite from " + plan.waste.part().getBlockPos().toShortString()
                        + ": " + sent + " to Reprocessor at " + plan.processor.part().getBlockPos().toShortString() + ", " + stored + " to storage.");
            }
        }
        var output = processor.getItemHandler(IoDirection.Output);
        if (!ingot(output.getStackInSlot(0), "blutonium")) return;
        plan.feeds.sort(Comparator.comparingInt(link -> link.machine().getFuelAmount()));
        for (var link : plan.feeds) {
            var target = port(link).getCapability(ForgeCapabilities.ITEM_HANDLER).orElse(null);
            if (move(output, target) > 0) break;
        }
    }

    private static ReactorSolidAccessPortEntity port(Link<MultiblockReactor> link) {
        return (ReactorSolidAccessPortEntity) link.part();
    }

    private static int move(IItemHandlerModifiable source, IItemHandler target) {
        if (target == null) return 0;
        var offer = source.extractItem(0, 64, true);
        int count = offer.getCount() - ItemHandlerHelper.insertItem(target, offer, true).getCount();
        if (count == 0) return 0;
        var taken = source.extractItem(0, count, false);
        var remainder = ItemHandlerHelper.insertItem(target, taken, false);
        if (!remainder.isEmpty()) source.setStackInSlot(0, remainder.copyWithCount(remainder.getCount() + source.getStackInSlot(0).getCount()));
        return taken.getCount() - remainder.getCount();
    }
}
