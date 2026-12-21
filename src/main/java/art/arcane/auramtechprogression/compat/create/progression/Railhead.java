package art.arcane.auramtechprogression.compat.create.progression;

import com.simibubi.create.Create;
import com.simibubi.create.api.contraption.storage.item.MountedItemStorageWrapper;
import com.simibubi.create.content.kinetics.belt.BeltBlock;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltPart;
import com.simibubi.create.content.schematics.cannon.LaunchedItem;
import com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.station.GlobalStation;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.ModList;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public final class Railhead {
    private static final String LINK = "auram.railhead";
    private static final String FLIGHTS = "auram.railhead.shots";
    private static final Map<ServerPlayer, Selection> SELECTIONS = new WeakHashMap<>();
    private static final int RANGE = 32;

    private Railhead() {}

    private record Selection(ServerLevel level, BlockPos pos, UUID station, UUID train, long expires) {}

    static void select(PlayerInteractEvent.RightClickBlock event) {
        var actor = event.getEntity();
        if (!actor.isShiftKeyDown()
                || event.getHand() != InteractionHand.MAIN_HAND || !event.getItemStack().is(Items.PAPER)
                || !CreationistProgress.ICON.equals(BuiltInRegistries.ITEM.getKey(actor.getOffhandItem().getItem()))
                || event.getUseBlock() == Event.Result.DENY || event.getUseItem() == Event.Result.DENY) return;
        BlockPos pos = event.getPos();
        if (!event.getLevel().hasChunkAt(pos) || !actor.canReach(pos, 0)) return;
        var tile = event.getLevel().getBlockEntity(pos);
        if (!(tile instanceof StationBlockEntity) && !(tile instanceof SchematicannonBlockEntity)) return;
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (!(actor instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();
        boolean unlink = tile instanceof SchematicannonBlockEntity cannon && linked(cannon);
        if (unlink && CreationistProgress.owner(tile) == player && level.mayInteract(player, pos)
                && !Claims.denied(player, pos, false)) {
            tile.getPersistentData().remove(LINK);
            tile.setChanged();
            SELECTIONS.remove(player);
            tell(player, "Railhead unlinked. The cannon uses nearby inventories again.");
            return;
        }
        if (CreationistAdaptations.railheadRank(player) < 1 || !access(player, pos, false)) return;
        if (tile instanceof StationBlockEntity station) {
            SELECTIONS.remove(player);
            GlobalStation dock = station.getStation();
            Train train = dock == null ? null : dock.getPresentTrain();
            if (!docked(player, dock, train)) {
                tell(player, "Park your freight train at this station first.");
                return;
            }
            SELECTIONS.put(player, new Selection(level, pos.immutable(), dock.id, train.id, level.getGameTime() + 600));
            tell(player, "Sneak-use paper on your loaded cannon within 32 blocks and 30s. It will spend cargo and gunpowder.");
            return;
        }
        var cannon = (SchematicannonBlockEntity) tile;
        if (CreationistProgress.owner(cannon) != player || cannon.inventory.getStackInSlot(0).isEmpty()) {
            tell(player, "Use your own Schematicannon with a schematic inside.");
            return;
        }
        Selection selection = SELECTIONS.remove(player);
        if (selection == null || selection.level != level || selection.expires < level.getGameTime()
                || !selection.pos.closerThan(pos, RANGE) || !access(player, selection.pos, false)
                || !(level.getBlockEntity(selection.pos) instanceof StationBlockEntity station)
                || station.getStation() == null || !selection.station.equals(station.getStation().id)
                || !docked(player, station.getStation(), Create.RAILWAYS.trains.get(selection.train))) {
            tell(player, "Select your docked train at a station within 32 blocks first.");
            return;
        }
        CompoundTag link = new CompoundTag();
        link.putLong("Pos", selection.pos.asLong());
        link.putUUID("Station", selection.station);
        link.putUUID("Train", selection.train);
        link.putUUID("Owner", player.getUUID());
        link.putString("Dimension", level.dimension().location().toString());
        cannon.getPersistentData().put(LINK, link);
        cannon.setChanged();
        tell(player, "Railhead linked. Start the cannon and stay within 32 blocks. Repeat to unlink.");
    }

    static void tell(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal(text), true);
    }

    static boolean access(ServerPlayer player, BlockPos pos, boolean place) {
        return access(player, CreationistAdaptations.Perk.PRINT, pos, place);
    }

    static boolean access(ServerPlayer player, CreationistAdaptations.Perk power, BlockPos pos, boolean place) {
        return permitted(player, pos, place) && CreationistAdaptations.access(player, power, pos, place);
    }

    static boolean permitted(ServerPlayer player, BlockPos pos, boolean place) {
        ServerLevel level = player.serverLevel();
        return level.isInWorldBounds(pos) && level.hasChunkAt(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.mayInteract(player, pos) && !Claims.denied(player, pos, place);
    }

    private static final class Claims {
        static boolean denied(ServerPlayer player, BlockPos pos, boolean place) {
            if (!ModList.get().isLoaded("ftbchunks")) return false;
            var api = FTBChunksAPI.api();
            return !api.isManagerLoaded() || api.getManager().shouldPreventInteraction(player, InteractionHand.MAIN_HAND,
                    pos, place ? Protection.EDIT_BLOCK : Protection.INTERACT_BLOCK, null);
        }
    }

    public static boolean linked(SchematicannonBlockEntity cannon) {
        return cannon.getPersistentData().contains(LINK);
    }

    static GlobalStation station(ServerPlayer owner, SchematicannonBlockEntity cannon, Train train) {
        CompoundTag link = cannon.getPersistentData().getCompound(LINK);
        BlockPos pos = BlockPos.of(link.getLong("Pos"));
        if (train == null || train.invalid || train.derailed || train.graph == null || !owner.getUUID().equals(train.owner)
                || !link.hasUUID("Owner") || !owner.getUUID().equals(link.getUUID("Owner"))
                || !link.hasUUID("Train") || !train.id.equals(link.getUUID("Train")) || !link.hasUUID("Station")
                || owner.serverLevel() != cannon.getLevel() || !link.getString("Dimension").equals(owner.level().dimension().location().toString())
                || !pos.closerThan(cannon.getBlockPos(), RANGE) || !cannon.getBlockPos().closerToCenterThan(owner.position(), RANGE)
                || !access(owner, cannon.getBlockPos(), false) || !access(owner, pos, false)
                || !(owner.level().getBlockEntity(pos) instanceof StationBlockEntity station)) return null;
        GlobalStation dock = station.getStation();
        return dock != null && !dock.assembling && dock.id.equals(link.getUUID("Station")) ? dock : null;
    }

    private static boolean docked(ServerPlayer player, GlobalStation station, Train train) {
        return train != null && !train.invalid && !train.derailed && !station.assembling && train.speed == 0
                && player.getUUID().equals(train.owner) && station.getPresentTrain() == train && !train.navigation.isActive();
    }

    static List<MountedItemStorageWrapper> cargo(ServerPlayer owner, Train train, BlockPos dock) {
        List<MountedItemStorageWrapper> cargo = new ArrayList<>();
        int remaining = 4096;
        for (var car : train.carriages) {
            var entity = car.anyAvailableEntity();
            if (car.storage == null || car.presentInMultipleDimensions() || entity == null || !entity.isAlive()
                    || entity.level() != owner.level() || !dock.closerThan(entity.blockPosition(), RANGE)
                    || !access(owner, entity.blockPosition(), false)) continue;
            var storage = car.storage.getMountedItems();
            if (storage.getSlots() <= remaining) {
                cargo.add(storage);
                remaining -= storage.getSlots();
            }
        }
        return cargo;
    }

    private static boolean allowedTarget(ServerPlayer owner, BlockPos target, BlockState state, int length) {
        if (!access(owner, target, true)) return false;
        if (state.getBlock() instanceof BeltBlock) {
            if (length > 256) return false;
            boolean start = state.getValue(BeltBlock.PART) == BeltPart.START;
            for (int index = 1; index < length; index++) {
                target = BeltBlock.nextSegmentPosition(state, target, start);
                if (!access(owner, target, true)) return false;
            }
        }
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && !access(owner, target.above(), true)) return false;
        return !state.hasProperty(BlockStateProperties.BED_PART)
                || access(owner, target.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING)), true);
    }

    public static RailheadCargo supply(SchematicannonBlockEntity cannon, ItemRequirement requirement) {
        ServerPlayer owner = CreationistProgress.owner(cannon);
        int rank = CreationistAdaptations.railheadRank(owner);
        CompoundTag link = cannon.getPersistentData().getCompound(LINK);
        if (rank < 1 || !link.hasUUID("Train") || cannon.hasCreativeCrate || cannon.remainingFuel <= 0) return null;
        Train train = Create.RAILWAYS.trains.get(link.getUUID("Train"));
        GlobalStation dock = station(owner, cannon, train);
        if (dock == null) return null;
        var allowed = new boolean[1];
        cannon.printer.handleCurrentTarget((pos, state, tile) -> allowed[0] = allowedTarget(owner, pos, state,
                        tile instanceof BeltBlockEntity belt ? belt.beltLength : 1),
                (pos, entity) -> allowed[0] = access(owner, pos, true));
        if (!allowed[0]) return null;
        for (var shot : cannon.flyingBlocks) {
            if (shot.ticksRemaining <= 0 || shot.target.equals(cannon.printer.getCurrentTarget())) return null;
        }
        if (!docked(owner, dock, train)) {
            if (rank >= 2 && !requirement.isEmpty() && owner.level().getGameTime() >= link.getLong("Retry")) {
                link.putLong("Retry", owner.level().getGameTime() + 200);
                RailheadRecall.call(owner, cannon, train, dock, requirement);
            }
            return null;
        }
        var payment = RailheadCargo.plan(cargo(owner, train, dock.getBlockEntityPos()), requirement.getRequiredItems());
        return payment != null && payment.pay() ? payment : null;
    }

    public static void launched(SchematicannonBlockEntity cannon, boolean freight) {
        var shot = cannon.flyingBlocks.get(cannon.flyingBlocks.size() - 1);
        if (!freight && (shot.stack.isEmpty() || !(shot instanceof LaunchedItem.ForBlockState))) return;
        CompoundTag data = cannon.getPersistentData();
        CompoundTag shots = data.getCompound(FLIGHTS);
        shots.putBoolean(Long.toString(shot.target.asLong()), freight);
        data.put(FLIGHTS, shots);
        cannon.setChanged();
    }

    public static boolean impact(SchematicannonBlockEntity cannon, LaunchedItem shot, ServerLevel level) {
        CompoundTag shots = cannon.getPersistentData().getCompound(FLIGHTS);
        String key = Long.toString(shot.target.asLong());
        if (!shots.contains(key)) return shot.update(level);
        ServerPlayer owner = CreationistProgress.owner(cannon);
        boolean freight = shots.getBoolean(key);
        if (!level.hasChunkAt(shot.target)) return false;
        if (freight) {
            if (CreationistAdaptations.railheadRank(owner) < 1 || owner.level() != level) return false;
            if (shot instanceof LaunchedItem.ForBlockState block) {
                if (!allowedTarget(owner, shot.target, block.state, shot instanceof LaunchedItem.ForBelt belt ? belt.length : 1)) return false;
            } else if (!access(owner, shot.target, true)) return false;
        }
        BlockState before = level.getBlockState(shot.target);
        if (!shot.update(level)) return false;
        shots.remove(key);
        cannon.setChanged();
        BlockState after = level.getBlockState(shot.target);
        if (!freight && owner != null && owner.level() == level && before != after && !after.isAir()) {
            CreationistProgress.work(owner, "build/paid_shot", 21, 2, 34);
        }
        return true;
    }
}
