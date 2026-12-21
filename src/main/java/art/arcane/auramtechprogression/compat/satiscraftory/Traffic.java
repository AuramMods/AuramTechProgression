package art.arcane.auramtechprogression.compat.satiscraftory;

import art.arcane.auramtechprogression.mixin.optimization.SplitterAccess;
import art.arcane.satiscraftory.block.*;
import art.arcane.satiscraftory.block.entity.*;
import art.arcane.satiscraftory.data.filter.SplitterFilterMode;
import art.arcane.satiscraftory.data.filter.SplitterOutput;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.ItemHandlerHelper;

import java.util.*;

import static art.arcane.auramtechprogression.compat.satiscraftory.FactoryFloor.*;
import static art.arcane.auramtechprogression.compat.satiscraftory.OptimizationAdaptations.*;
import static art.arcane.auramtechprogression.compat.satiscraftory.OptimizationAdaptations.Perk.*;

public final class Traffic {
    private final Map<SmelterBlockEntity, Long> faults = new WeakHashMap<>();
    private final Set<SmartSplitterBlockEntity> routers = new HashSet<>();
    private final EnumMap<SplitterOutput, Integer> shares = new EnumMap<>(SplitterOutput.class);
    private int delivered;
    private long until;
    private BlockPos lamp;
    private long flash = -1;

    public static void refused(BlockEntity source, ItemStack input) {
        if (source instanceof ConveyorBlockEntity belt && belt.getEndPos() != null) {
            var pos = belt.getEndPos().relative(belt.getEndFacing());
            if (belt.getLevel() == null || !belt.getLevel().hasChunkAt(pos)) return;
            source = belt.getLevel().getBlockEntity(pos);
        }
        if (!(source instanceof SmelterBlockEntity smelter) || input.isEmpty()) return;
        var owner = OptimizationProgress.owner(smelter);
        if (owner == null || !permits(owner, THERMAL, 1, smelter.getBlockPos(), false)) return;
        var traffic = get(owner).traffic;
        long now = owner.level().getGameTime();
        if (now < traffic.faults.getOrDefault(smelter, 0L)) return;
        traffic.faults.put(smelter, now + 40);
        var pos = smelter.getBlockPos();
        var energy = smelter.getCapability(ForgeCapabilities.ENERGY).resolve();
        boolean low = energy.isPresent() && energy.get().getEnergyStored() < SmelterBlockEntity.ENERGY_PER_ITEM
                && owner.level().getRecipeManager().getRecipeFor(RecipeType.SMELTING, new SimpleContainer(input.copyWithCount(1)), owner.level()).isPresent();
        if (low) owner.serverLevel().playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.7f, 1);
        else for (double offset : new double[]{0.25, 0.75}) owner.serverLevel().sendParticles(owner, ParticleTypes.LARGE_SMOKE, true,
                pos.getX() + offset, pos.getY() + 1, pos.getZ() + 0.5, 4, 0.05, 0.1, 0.05, 0.01);
        traffic.light(owner, low ? 16 : 4);
        traffic.flash = low ? -1 : now + 10;
    }

    void tick(ServerPlayer player) {
        if (flash >= 0 && player.level().getGameTime() >= flash) {
            flash = -1;
            light(player, 4);
        }
    }

    private void light(ServerPlayer player, int ticks) {
        if (lamp == null || !permits(player, THERMAL, 3, lamp, true)) return;
        var level = player.serverLevel();
        var state = level.getBlockState(lamp);
        if (!state.is(Blocks.REDSTONE_LAMP) || state.getValue(RedstoneLampBlock.LIT)) return;
        level.setBlockAndUpdate(lamp, state.setValue(RedstoneLampBlock.LIT, true));
        level.scheduleTick(lamp, Blocks.REDSTONE_LAMP, ticks);
    }

    void use(ServerPlayer player, BlockEntity device, BlockPos pos, Direction face) {
        var hand = player.getMainHandItem();
        if (hand.is(Items.REDSTONE_LAMP)) {
            lamp = pos.equals(lamp) ? null : pos.immutable();
            tell(player, lamp == null ? "Alarm off." : "Alarm linked at " + pos.toShortString());
        } else if (hand.is(Items.COMPASS)) {
            trace(player, device);
        } else if (device instanceof SmartSplitterBlockEntity smart) {
            if (hand.is(Items.LEVER)) {
                boolean clear = !shares.isEmpty() || routers.contains(smart) && player.level().getGameTime() < until;
                shares.clear();
                routers.clear();
                if (!clear) routers.add(smart);
                tell(player, clear ? "Native routing restored." : "Only overflow for one minute.");
            } else {
                var lane = SplitterOutput.fromDirection(smart.getBlockState().getValue(SplitterBlock.INPUT_FACING), face);
                if (lane == null) { tell(player, "Aim at an output face."); return; }
                if (!routers.contains(smart)) shares.clear();
                routers.clear();
                for (var node : connected(player, smart, READOUT)) if (node instanceof SmartSplitterBlockEntity other) routers.add(other);
                shares.put(lane, hand.getCount());
                delivered = 0;
                tell(player, routers.size() + " splitters for one minute: " + shares);
            }
            until = player.level().getGameTime() + 1200;
        }
    }

    public static boolean allow(SplitterBlockEntity device, Direction side, boolean overflow) {
        if (!(device instanceof SmartSplitterBlockEntity smart)) return true;
        var floor = active(smart);
        if (floor == null) return true;
        var traffic = floor.traffic;
        if (!traffic.routers.contains(smart) || smart.getLevel().getGameTime() >= traffic.until) return true;
        var owner = OptimizationProgress.owner(smart);
        var pos = smart.getBlockPos();
        if (!permits(owner, READOUT, traffic.shares.isEmpty() ? 2 : 3, pos, true)) return true;
        if (!permitted(owner, pos.relative(side), false)) return false;
        if (traffic.shares.isEmpty()) return overflow || Arrays.stream(SplitterOutput.values()).noneMatch(lane -> smart.mode(lane) == SplitterFilterMode.OVERFLOW);
        if (traffic.shares.size() < 2 || overflow) return true;
        int ticket = Math.floorMod(traffic.delivered, traffic.shares.values().stream().mapToInt(Integer::intValue).sum());
        for (var entry : traffic.shares.entrySet()) {
            ticket -= entry.getValue();
            if (ticket < 0) return side == entry.getKey().direction(smart.getBlockState().getValue(SplitterBlock.INPUT_FACING));
        }
        return true;
    }

    public static void accepted(SmartSplitterBlockEntity smart) {
        var floor = active(smart);
        if (floor != null && floor.traffic.routers.contains(smart)) floor.traffic.delivered++;
    }

    private void trace(ServerPlayer player, BlockEntity device) {
        ItemStack sample = ItemStack.EMPTY;
        boolean smoke = device instanceof SmelterBlockEntity;
        if (!smoke) {
            var input = device.getCapability(ForgeCapabilities.ITEM_HANDLER, device.getBlockState().getValue(SplitterBlock.INPUT_FACING)).resolve();
            if (input.isPresent()) sample = input.get().getStackInSlot(0).copyWithCount(1);
            if (sample.isEmpty()) { tell(player, "Wait for a queued item."); return; }
        }
        var seen = new HashSet<BlockPos>();
        while (device != null && seen.size() < 24 && seen.add(device.getBlockPos())) {
            var pos = device.getBlockPos();
            if (!permits(player, smoke ? THERMAL : READOUT, smoke ? 2 : 1, pos, false)) break;
            player.serverLevel().sendParticles(player, smoke ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.END_ROD,
                    true, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 3, 0.1, 0.1, 0.1, 0.01);
            Direction side;
            var state = device.getBlockState();
            if (device instanceof ConveyorBlockEntity belt && belt.getEndPos() != null) {
                pos = belt.getEndPos();
                side = belt.getEndFacing();
            } else if (device instanceof SmelterBlockEntity) {
                side = state.getValue(SmelterBlock.INPUT_FACING).getOpposite();
                if (device.getCapability(ForgeCapabilities.ENERGY).resolve().map(energy -> energy.getEnergyStored() < 1000).orElse(false)) {
                    tell(player, "Low power at " + pos.toShortString()); return;
                }
            } else if (device instanceof CraftingMachineBlockEntity machine) {
                side = state.getValue(CraftingMachineBlock.OUTPUT_FACING);
                sample = machine.template();
            } else if (device instanceof MergerBlockEntity) side = state.getValue(MergerBlock.OUTPUT_FACING);
            else if (device instanceof SplitterBlockEntity router) {
                side = route(player, router, sample);
                if (side == null) { tell(player, "Blocked splitter at " + pos.toShortString()); return; }
            } else { tell(player, "Receiver at " + pos.toShortString()); return; }
            var next = pos.relative(side);
            var receiver = at(player, next);
            if (receiver == null || !(receiver instanceof ConveyorBlockEntity || receiver instanceof SplitterBlockEntity)
                    && !accepts(receiver, side, sample)) { tell(player, "Blocked output at " + pos.toShortString()); return; }
            device = receiver;
        }
        tell(player, "Trace ended at a loop, boundary or access limit.");
    }

    private static Direction route(ServerPlayer player, SplitterBlockEntity router, ItemStack sample) {
        var input = router.getBlockState().getValue(SplitterBlock.INPUT_FACING);
        var access = (SplitterAccess) router;
        for (boolean overflow : new boolean[]{false, true}) {
            for (int offset = 0; offset < 3; offset++) {
                var lane = SplitterOutput.values()[2 - (access.auram$next() + offset) % 3];
                var side = lane.direction(input);
                if (!sample.isEmpty() && !access.auram$matches(side, sample, overflow) || !allow(router, side, overflow)) continue;
                var receiver = at(player, router.getBlockPos().relative(side));
                if (receiver != null && accepts(receiver, side, sample)) return side;
            }
        }
        return null;
    }

    private static boolean accepts(BlockEntity device, Direction side, ItemStack sample) {
        var handler = device.getCapability(ForgeCapabilities.ITEM_HANDLER, side.getOpposite()).resolve();
        if (handler.isEmpty()) return false;
        if (!sample.isEmpty()) return ItemHandlerHelper.insertItemStacked(handler.get(), sample.copyWithCount(1), true).isEmpty();
        for (int slot = 0; slot < Math.min(128, handler.get().getSlots()); slot++) {
            if (handler.get().getStackInSlot(slot).getCount() < handler.get().getSlotLimit(slot)) return true;
        }
        return false;
    }
}
