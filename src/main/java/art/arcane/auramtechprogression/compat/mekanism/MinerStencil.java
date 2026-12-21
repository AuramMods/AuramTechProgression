package art.arcane.auramtechprogression.compat.mekanism;

import art.arcane.auram.compat.adapt.GameplaySkillXp;
import art.arcane.auramtechprogression.compat.mekanism.MekanistAdaptations.Perk;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.common.content.miner.MinerFilter;
import mekanism.common.content.miner.MinerItemStackFilter;
import mekanism.common.tile.machine.TileEntityDigitalMiner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class MinerStencil {
    private static final String PLAN = "AuramStencil";
    private static final String OUTPUT = "AuramMined";
    private static final Map<Player, Drawing> drawings = new HashMap<>();
    private record Drawing(TileEntityDigitalMiner miner, BlockPos start) {}
    public record Phase(Long2ObjectMap<BitSet> targets, Item filler) {}

    public static void mined(TileEntityDigitalMiner miner, List<ItemStack> drops) {
        for (var stack : drops) if (!stack.isEmpty()) {
            miner.getPersistentData().put(OUTPUT, stack.copyWithCount(1).save(new CompoundTag()));
            miner.markForSave();
            break;
        }
        MekanistProgress.mined(miner);
    }

    private static boolean collect(ServerPlayer player, TileEntityDigitalMiner miner) {
        if (!GameplaySkillXp.eligible(player) || !MekanistAdaptations.access(player, Perk.SURVEY, miner.getBlockPos())) return false;
        var data = miner.getPersistentData();
        var output = ItemStack.of(data.getCompound(OUTPUT));
        if (output.isEmpty() || player.getInventory().getFreeSlot() < 0) return MekanistTools.say(player, "Leave room and wait for mined output.");
        for (var slot : miner.getInventorySlots(null)) {
            if (!ItemStack.isSameItemSameTags(slot.getStack(), output)) continue;
            var taken = slot.extractItem(slot.getCount(), Action.EXECUTE, AutomationType.MANUAL);
            if (taken.isEmpty()) continue;
            data.remove(OUTPUT);
            miner.markForSave();
            player.getInventory().placeItemBackInInventory(taken);
            MekanistProgress.collected(player);
            return MekanistTools.say(player, "Collected the Miner’s output.");
        }
        return MekanistTools.say(player, "Wait for the next mined stack.");
    }

    static boolean tap(ServerPlayer player, BlockPos pos) {
        var off = player.getOffhandItem();
        if (player.level().getBlockEntity(pos) instanceof TileEntityDigitalMiner miner) {
            if (!MekanistTools.owns(player, miner)) return false;
            if (player.getMainHandItem().isEmpty()) return collect(player, miner);
            if (!MekanistAdaptations.access(player, Perk.SURVEY, pos)) return false;
            if (off.is(Items.PAPER)) {
                clear(player);
                miner.reset();
                miner.getPersistentData().remove(PLAN);
                miner.markForSave();
                return MekanistTools.say(player, "Stencil erased. Start a new search.");
            }
            if (MekanistAdaptations.benefit(player, Perk.SURVEY) == 0) return false;
            drawings.put(player, new Drawing(miner, null));
            return MekanistTools.say(player, "Tap two opposite corners with the stick.");
        }
        var drawing = drawings.get(player);
        if (drawing == null) return false;
        var miner = drawing.miner;
        int rank = MekanistTools.rank(player, Perk.SURVEY, pos);
        if (rank == 0 || !MekanistTools.owns(player, miner) || !MekanistAdaptations.access(player, Perk.SURVEY, miner.getBlockPos())) {
            clear(player);
            return false;
        }
        if (drawing.start == null) {
            drawings.put(player, new Drawing(miner, pos.immutable()));
            return MekanistTools.say(player, "First corner set.");
        }
        if (!MekanistAdaptations.access(player, Perk.SURVEY, drawing.start)) return false;
        var plan = miner.getPersistentData().getCompound(PLAN).copy();
        boolean cut = off.is(Items.SHEARS);
        boolean fill = off.getItem() instanceof BlockItem block && !block.getBlock().defaultBlockState().hasBlockEntity()
                && block.getBlock().defaultBlockState().isCollisionShapeFullBlock(player.level(), pos);
        if (!off.isEmpty() && !cut && !fill) return MekanistTools.say(player, "Hold shears, a solid filler block or nothing offhand.");
        if (cut && (rank < 2 || !plan.contains("Boxes")) || fill && rank < 3) return MekanistTools.say(player, "Check your rank and draw the outer box first.");
        if (!fill && !cut) plan = new CompoundTag();
        String key = cut ? "Cuts" : "Boxes";
        var boxes = plan.getList(key, Tag.TAG_COMPOUND);
        if (boxes.size() >= 8) return MekanistTools.say(player, "Eight shapes saved. Erase the stencil to start over.");
        var shape = new CompoundTag();
        shape.putLong("From", drawing.start.asLong());
        shape.putLong("To", pos.asLong());
        if (fill) shape.putString("Filler", BuiltInRegistries.ITEM.getKey(off.getItem()).toString());
        boxes.add(shape);
        plan.put(key, boxes);
        plan.putInt("Rank", Math.max(plan.getInt("Rank"), fill ? 3 : cut ? 2 : 1));
        miner.reset();
        miner.getPersistentData().put(PLAN, plan);
        miner.markForSave();
        drawings.put(player, new Drawing(miner, null));
        return MekanistTools.say(player, (cut ? "Protected area " : "Mining box ") + boxes.size() + " saved. Start a new search.");
    }

    public static boolean present(TileEntityDigitalMiner miner) {
        return miner.getPersistentData().contains(PLAN);
    }

    public static boolean allowed(TileEntityDigitalMiner miner) {
        var owner = MekanistProgress.owner(miner);
        return owner != null && MekanistTools.owns(owner, miner) && MekanistTools.rank(owner, Perk.SURVEY, miner.getBlockPos())
                >= miner.getPersistentData().getCompound(PLAN).getInt("Rank");
    }

    public static boolean canMine(TileEntityDigitalMiner miner, BlockPos pos) {
        var owner = MekanistProgress.owner(miner);
        return owner != null && MekanistAdaptations.access(owner, Perk.SURVEY, pos);
    }

    private static BoundingBox bounds(CompoundTag box) {
        return BoundingBox.fromCorners(BlockPos.of(box.getLong("From")), BlockPos.of(box.getLong("To")));
    }

    public static ArrayDeque<Phase> queue(TileEntityDigitalMiner miner, Long2ObjectMap<BitSet> found) {
        var plan = miner.getPersistentData().getCompound(PLAN);
        var cuts = new ArrayList<BoundingBox>();
        for (var cut : plan.getList("Cuts", Tag.TAG_COMPOUND)) cuts.add(bounds((CompoundTag) cut));
        var boxes = new ArrayList<BoundingBox>();
        var phases = new ArrayList<Phase>();
        for (var tag : plan.getList("Boxes", Tag.TAG_COMPOUND)) {
            var box = (CompoundTag) tag;
            boxes.add(bounds(box));
            Item filler = box.contains("Filler") ? BuiltInRegistries.ITEM.get(ResourceLocation.parse(box.getString("Filler"))) : Items.AIR;
            phases.add(new Phase(new Long2ObjectLinkedOpenHashMap<>(), filler));
        }
        var start = miner.getStartingPos();
        int diameter = miner.getDiameter();
        for (var entry : found.long2ObjectEntrySet()) {
            var bits = entry.getValue();
            targets: for (int index = bits.nextSetBit(0); index >= 0; index = bits.nextSetBit(index + 1)) {
                var target = TileEntityDigitalMiner.getOffsetForIndex(start, diameter, index);
                for (var cut : cuts) if (cut.isInside(target)) continue targets;
                for (int phase = 0; phase < boxes.size(); phase++) if (boxes.get(phase).isInside(target)) {
                    phases.get(phase).targets.computeIfAbsent(entry.getLongKey(), ignored -> new BitSet()).set(index);
                    break;
                }
            }
        }
        phases.removeIf(phase -> phase.targets.isEmpty());
        return new ArrayDeque<>(phases);
    }

    public static MinerFilter<?> replacement(Phase phase, MinerFilter<?> stock) {
        if (phase == null || phase.filler == Items.AIR) return stock;
        var filter = new MinerItemStackFilter();
        filter.requiresReplacement = true;
        filter.replaceTarget = phase.filler;
        return filter;
    }

    public static boolean filler(TileEntityDigitalMiner miner, Item item) {
        if (!present(miner) || item == Items.AIR) return false;
        var name = BuiltInRegistries.ITEM.getKey(item).toString();
        for (var box : miner.getPersistentData().getCompound(PLAN).getList("Boxes", Tag.TAG_COMPOUND))
            if (name.equals(((CompoundTag) box).getString("Filler"))) return true;
        return false;
    }

    static void clear(Player player) {
        drawings.remove(player);
    }
}
