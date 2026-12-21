package art.arcane.auram.playtest;

import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.weather.OverworldWeather;
import art.arcane.auram.weather.WindPower;
import art.arcane.auramtechprogression.compat.engineer.EngineerProgress;
import blusunrize.immersiveengineering.common.blocks.wooden.WoodenCrateBlockEntity;
import blusunrize.immersiveengineering.common.items.WireCoilItem;
import com.simibubi.create.content.contraptions.actors.seat.SeatBlock;
import com.simibubi.create.content.contraptions.bearing.BearingContraption;
import com.simibubi.create.content.contraptions.bearing.WindmillBearingBlockEntity;
import com.simibubi.create.content.contraptions.pulley.PulleyBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollOptionBehaviour;
import com.simibubi.create.infrastructure.config.AllConfigs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import java.util.List;
import static art.arcane.auram.playtest.Playtest.*;

final class Rescue {
    private static final Id SKILL = Id.parse("auram:engineer");
    private static final Id WIRE = Id.parse("auram:engineer/line_surveyor");
    private static BlockPos mill;
    private static BlockPos dock;
    private static Villager rider;
    private static int launched;
    private static boolean moving;
    private static boolean delivered;
    private static WindmillBearingBlockEntity bearing;
    private static PulleyBlockEntity pulley;

    static void start(ServerPlayer crew, BlockPos target) {
        mill = target;
        dock = mill.south(6).below(2);
        var level = crew.serverLevel();
        AuramSkills.assign(crew, EngineerProgress.SKILL);
        locked(crew, SKILL, WIRE);
        crew.setNoGravity(true);
        crew.teleportTo(dock.getX()+.5, dock.getY(), dock.getZ()-1.5);
        for (var pos : List.of(dock, dock.east(10))) {
            level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(EngineerProgress.id("connector_lv_relay")).defaultBlockState());
        }
        var seat = mill.west(2).below(7);
        level.setBlockAndUpdate(seat.east(), Blocks.SLIME_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(seat, create("red_seat"));
        rider = EntityType.VILLAGER.create(level);
        rider.setNoAi(true);
        rider.moveTo(seat.getX()+.5, seat.getY()+.5, seat.getZ()+.5);
        level.addFreshEntity(rider);
        SeatBlock.sitDown(level, seat, rider);
        check(rider.isPassenger(), "rescue seat");
        TechLab.observed("rescue ready, villager at "+seat+" initial wind="+OverworldWeather.falloutWind(level,mill));
    }

    private static BlockState create(String name) {
        var state = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create",name)).defaultBlockState();
        check(!state.isAir(),name);
        return state;
    }

    private static void send(ServerPlayer crew) {
        var level = crew.serverLevel();
        var wire = new ItemStack(BuiltInRegistries.ITEM.get(EngineerProgress.id("wirecoil_copper")));
        crew.setItemInHand(InteractionHand.MAIN_HAND, wire);
        for (var pos : List.of(dock, dock.east(10))) {
            crew.teleportTo(pos.getX()+.5, pos.getY(), pos.getZ()-1.5);
            WireCoilItem.doCoilUse((WireCoilItem) wire.getItem(), crew, level, pos, InteractionHand.MAIN_HAND,
                    Direction.UP, pos.getX()+.5f, pos.getY()+.5f, pos.getZ()+.5f);
        }
        check(wire.isEmpty(), "rescue wire not paid");
        for (int rank=1; rank<=3; rank++) purchase(crew, SKILL, WIRE, rank);
        var crate = new ItemStack(BuiltInRegistries.ITEM.get(EngineerProgress.id("crate")));
        var supplies = net.minecraft.core.NonNullList.withSize(27, ItemStack.EMPTY);
        supplies.set(0, new ItemStack(Items.GOLDEN_APPLE, 4));
        net.minecraft.world.ContainerHelper.saveAllItems(crate.getOrCreateTag(),supplies);
        crew.setShiftKeyDown(true);
        crew.setItemInHand(InteractionHand.MAIN_HAND, crate);
        var event = new LeftClickBlock(crew, dock.east(10), Direction.UP, LeftClickBlock.Action.START);
        MinecraftForge.EVENT_BUS.post(event);
        check(event.isCanceled() && crew.getMainHandItem().isEmpty(), "loaded crate not dispatched");
        TechLab.observed("Line Crew paid coil and sent four golden apples across ten blocks");
    }

    static void tick(ServerPlayer crew, int ticks) throws Exception {
        var level = crew.serverLevel();
        var wind = OverworldWeather.falloutWind(level,mill);
        float power = OverworldWeather.windPower(level,mill);
        if (ticks%100==0) TechLab.observed("wind="+wind+" factor="+power+" rider="+rider.getY()+" rpm="+(bearing==null?0:bearing.getGeneratedSpeed())+" lift="+(pulley==null?0:pulley.getSpeed()));
        if (bearing==null) {
            if (ticks<80 || wind.x<.48 || wind.z>-.25 || power<1.35) return;
            for (int rope=1; rope<=6; rope++) level.setBlock(mill.west().below(rope),create(rope==6 ? "pulley_magnet" : "rope"),2);
            level.setBlockAndUpdate(mill.west(),create("rope_pulley").setValue(BlockStateProperties.HORIZONTAL_AXIS,Direction.Axis.X));
            pulley=(PulleyBlockEntity)level.getBlockEntity(mill.west());
            level.setBlockAndUpdate(mill,create("windmill_bearing").setValue(BlockStateProperties.FACING,Direction.EAST));
            bearing=(WindmillBearingBlockEntity)level.getBlockEntity(mill);
            var field=WindmillBearingBlockEntity.class.getDeclaredField("movementDirection");
            field.setAccessible(true);
            ((ScrollOptionBehaviour<?>)field.get(bearing)).setValue(1);
            for (var pos : BlockPos.betweenClosed(mill.east().north(3).below(3),mill.east().south(4).above(4))) {
                level.setBlock(pos,create("white_sail").setValue(BlockStateProperties.FACING,Direction.EAST),2);
            }
            bearing.assemble();
            check(bearing.isRunning(),"windmill: "+bearing.getLastAssemblyException());
            return;
        }
        if (launched==0) {
            if (pulley.getAttachedContraption()==null || pulley.getSpeed()>=0 || Math.floorMod(mill.hashCode()-level.getGameTime(),20)!=0) return;
            int sails=((BearingContraption)bearing.getMovedContraption().getContraption()).getSailBlocks();
            int stock=Math.min(16, Math.max(1, sails/AllConfigs.server().kinetics.windmillSailsPerRPM.get()));
            float rpm = -WindPower.roundPositive(stock*power,8);
            if (bearing.getGeneratedSpeed()!=rpm || rpm>=-stock || pulley.getSpeed()!=rpm) return;
            TechLab.observed("Atmos drove pulley: sails="+sails+" stock="+stock+" wind="+wind+" factor="+power+" measured="+pulley.getSpeed());
            send(crew);
            launched=ticks;
        }
        if (ticks-launched==20) {
            check(!level.getEntitiesOfClass(ItemEntity.class,new AABB(dock.east(5)).inflate(1.5)).isEmpty(),"midspan");
            moving=pulley.getAttachedContraption()!=null && rider.getY()>mill.getY()-6.8 && rider.isPassenger();
            TechLab.observed("midspan trolley, lift rider at "+rider.getY());
        }
        if (ticks-launched==41) {
            var crates=level.getEntitiesOfClass(ItemEntity.class,new AABB(dock).inflate(1.5), item -> item.getItem().is(BuiltInRegistries.ITEM.get(EngineerProgress.id("crate"))));
            check(crates.size()==1,"rescue delivery "+crates);
            var endpoint=dock.west();
            level.setBlockAndUpdate(endpoint,BuiltInRegistries.BLOCK.get(EngineerProgress.id("crate")).defaultBlockState());
            var box=(WoodenCrateBlockEntity)level.getBlockEntity(endpoint);
            box.onBEPlaced(crates.get(0).getItem());
            crates.get(0).discard();
            check(box.getItem(0).is(Items.GOLDEN_APPLE) && box.getItem(0).getCount()==4,"missing supplies");
            delivered=true;
        }
        if (delivered && rider.getY()>=mill.getY()-1.1 && rider.isAlive()) {
            check(moving,"lift stalled in transit");
            TechLab.observed("pair:852 rescued villager at "+rider.getY()+", one crate delivered with four golden apples");
            bearing.disassemble();
            TechLab.finish();
        }
    }
}
