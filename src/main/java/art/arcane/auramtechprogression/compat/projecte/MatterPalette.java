package art.arcane.auramtechprogression.compat.projecte;

import moze_intel.projecte.gameObjs.block_entities.CondenserBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.event.level.BlockEvent;

import java.lang.ref.WeakReference;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import static art.arcane.auramtechprogression.compat.projecte.Alchemy.tell;
import static art.arcane.auramtechprogression.compat.projecte.EquivalenceAdaptations.Perk.STEP;

final class MatterPalette {
    private static final Map<ServerPlayer, MatterPalette> PALETTES = new WeakHashMap<>();
    private final Map<Item, WeakReference<CondenserBlockEntity>> sources = new LinkedHashMap<>();
    private record Placement(BlockPos pos, Item item, int slot, int count) {}
    private Placement pending;
    private int next;

    static boolean bind(ServerPlayer player, BlockPos pos) {
        if (!(player.level().getBlockEntity(pos) instanceof CondenserBlockEntity machine)) return false;
        var sample = player.getMainHandItem();
        if (EquivalenceProgress.owner(machine) != player || !machine.isStackEqualToLock(sample)
                || Alchemy.price(player, sample) == 0 || !(sample.getItem() instanceof BlockItem block)
                || !Alchemy.ordinary(block.getBlock().defaultBlockState())) {
            tell(player, "Match your Condenser target with a learned ordinary block.");
            return true;
        }
        var palette = PALETTES.computeIfAbsent(player, ignored -> new MatterPalette());
        if (EquivalenceAdaptations.rank(player, STEP) < 2) palette.sources.clear();
        if (palette.sources.size() >= 8 && !palette.sources.containsKey(block)) palette.sources.remove(palette.sources.keySet().iterator().next());
        palette.sources.put(block, new WeakReference<>(machine));
        palette.next = palette.sources.size() == 1 ? 0 : 1;
        tell(player, "Bound " + sample.getHoverName().getString() + " to " + pos.toShortString());
        return true;
    }

    private boolean draw(ServerPlayer player, Item item, int required) {
        var source = sources.get(item);
        var machine = source == null ? null : source.get();
        var sample = new ItemStack(item);
        if (machine == null || machine.isRemoved() || machine.getLevel() != player.level()
                || !EquivalenceAdaptations.permits(player, STEP, required, machine.getBlockPos(), true)
                || player.level().getBlockEntity(machine.getBlockPos()) != machine || EquivalenceProgress.owner(machine) != player
                || !machine.isStackEqualToLock(sample) || Alchemy.price(player, sample) == 0) return false;
        var output = machine.getOutput();
        for (int slot = 0; slot < output.getSlots(); slot++) {
            if (ItemStack.isSameItemSameTags(sample, output.getStackInSlot(slot)) && !output.extractItem(slot, 1, false).isEmpty()) return true;
        }
        return false;
    }

    static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative() || player.level().restoringBlockSnapshots) return;
        var palette = PALETTES.get(player);
        var main = player.getMainHandItem();
        int slot = player.getInventory().selected;
        if (!(main.getItem() instanceof BlockItem blockItem) || !event.getPlacedBlock().is(blockItem.getBlock())) {
            main = player.getOffhandItem();
            slot = net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND;
        }
        if (palette != null && main.getItem() instanceof BlockItem block && palette.sources.containsKey(block)
                && event.getPlacedBlock().is(block.getBlock()) && !main.hasTag()) {
            palette.pending = new Placement(event.getPos().immutable(), block, slot, main.getCount());
        }
    }

    static void refill(ServerPlayer player) {
        var palette = PALETTES.get(player);
        if (palette == null || palette.pending == null) return;
        var placed = palette.pending;
        palette.pending = null;
        var stack = player.getInventory().getItem(placed.slot);
        if (!EquivalenceAdaptations.permits(player, STEP, 1, placed.pos, true)
                || !player.level().getBlockState(placed.pos).is(Block.byItem(placed.item)) || stack.getCount() >= placed.count
                || !stack.isEmpty() && (!stack.is(placed.item) || stack.hasTag()) || !palette.draw(player, placed.item, 1)) return;
        if (stack.isEmpty()) player.getInventory().setItem(placed.slot, new ItemStack(placed.item));
        else stack.grow(1);
    }

    static void cycle(ServerPlayer player) {
        var palette = PALETTES.get(player);
        if (palette == null) return;
        var previous = player.getOffhandItem();
        int slot = player.getInventory().getFreeSlot();
        if (!previous.isEmpty() && slot < 0) {
            tell(player, "Make room for your offhand stack.");
            return;
        }
        var colors = List.copyOf(palette.sources.keySet());
        for (int step = 0; step < colors.size(); step++) {
            var item = colors.get(palette.next);
            palette.next = (palette.next + 1) % colors.size();
            if (previous.is(item) || !palette.draw(player, item, 2)) continue;
            if (!previous.isEmpty()) player.getInventory().setItem(slot, previous);
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(item));
            return;
        }
        tell(player, "No other bound block is in stock.");
    }

    static void paint(ServerPlayer player, BlockPos start, Direction face) {
        var palette = PALETTES.get(player);
        if (palette == null || face == null || !face.getAxis().isHorizontal() || !(player.getOffhandItem().getItem() instanceof BlockItem block)) return;
        var original = player.level().getBlockState(start);
        if (!Alchemy.ordinary(original) || original.is(block.getBlock())) return;
        int changed = 0;
        for (int row = 0; row < 4; row++) {
            for (int column = 0; column < 4; column++) {
                var pos = start.above(row).relative(face.getCounterClockWise(), column);
                if (!EquivalenceAdaptations.permits(player, STEP, 3, pos, true) || player.level().getBlockState(pos) != original) continue;
                if (Alchemy.replace(player, pos, original, block.getBlock().defaultBlockState(), () -> palette.draw(player, block, 3))) {
                    player.getInventory().placeItemBackInInventory(new ItemStack(original.getBlock()));
                    changed++;
                }
            }
        }
        tell(player, "Repainted and reclaimed " + changed + " blocks.");
    }
}
