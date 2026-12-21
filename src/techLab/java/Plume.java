package art.arcane.auram.playtest;

import art.arcane.adapt.api.player.LearnOptions;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.atmos.compat.nuclear.NuclearcraftWeather;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.weather.OverworldWeather;
import art.arcane.auram.weather.WeatherNetwork;
import art.arcane.auramtechprogression.compat.nuclear.CleanRoom;
import art.arcane.auramtechprogression.compat.nuclear.NuclearAdaptations;
import art.arcane.auramtechprogression.compat.nuclear.NuclearProgress;
import java.util.ArrayList;
import java.util.List;
import nc.processor.RadiationScrubber;
import nc.radiation.PlayerRadiation;
import nc.radiation.WorldRadiation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;
import static art.arcane.auram.playtest.Playtest.*;

final class Plume {
    private static final Id SURVEY = Id.parse("auram:nuclear/shield_fit");
    private final Receiver scout = new Receiver();
    private int startEnergy;
    private static final Id SKILL = Id.parse("auram:nuclear");
    private static final Id POWER = Id.parse("auram:nuclear/filter_tuning");
    private static final BlockPos FIRST = new BlockPos(84, 181, 84);
    private static final BlockPos SECOND = FIRST.south(2);
    private static final BlockPos WEST = FIRST.west(16);
    private static final BlockPos EAST = FIRST.east(16);
    private ServerPlayer actor;
    private RadiationScrubber first;
    private RadiationScrubber second;
    private IEnergyStorage energy;
    private String report;
    private int points;

    private int phase;
    private int next;

    void receive(Packet<?> packet) {
        scout.receive(packet);
        if (packet instanceof ClientboundLevelParticlesPacket) points++;
        if (packet instanceof ClientboundSystemChatPacket chat && chat.content().getString().startsWith("Scrubber covers")) report = chat.content().getString();
    }

    void tick(ServerPlayer visitor, int ticks, boolean shutdown) throws Exception {
        if (ticks < 55 || ticks < next) return;
        next = ticks + 10;
        actor = visitor;
        var level = actor.serverLevel();
        if (ticks % 100 == 55) TechLab.observed("plume phase="+phase+" hot="+scout.hot+" rank="+scout.rank+" wind="+OverworldWeather.falloutWind(level,FIRST));
        switch (phase) {
            case 0 -> {
                for (var pos : BlockPos.betweenClosed(80,179,80,88,182,88)) level.setBlockAndUpdate(pos, (pos.getY()==179 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
                level.getChunkAt(WEST);
                aim(FIRST);
                AuramSkills.assign(actor, NuclearProgress.SKILL);
                locked(actor, SKILL, SURVEY);
                locked(actor, SKILL, POWER);
                var geiger = new ItemStack(BuiltInRegistries.ITEM.get(NuclearProgress.itemId("geiger_counter")));
                actor.setItemInHand(InteractionHand.MAIN_HAND, geiger);
                geiger.use(level, actor, InteractionHand.MAIN_HAND);
                check(NuclearProgress.has(actor, "field/survey"), "Geiger unlock");
                purchase(actor,SKILL,SURVEY,1);
                scout.source = new ChunkPos(WEST);
                var set = WorldRadiation.class.getDeclaredMethod("setChunkRate", ServerLevel.class, ChunkPos.class, double.class);
                set.setAccessible(true);
                set.invoke(null,level,scout.source, NuclearcraftWeather.minimumHarmfulRate()*64);
                WorldRadiation.addLeak(level,WEST,.025);
                first = place(FIRST);
                second = place(SECOND);
                energy = energy(first);
                actor.openMenu(first);
                actor.containerMenu.setCarried(media());
                actor.containerMenu.clicked(0, 0, ClickType.PICKUP, actor);
                actor.closeContainer();
                actor.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                second.inventory().insertItem(0,media(),false);
                energy(second).receiveEnergy(1000000,false);
                energy.receiveEnergy(1000000,false);
                startEnergy = energy.getEnergyStored();
                wind(3);
            }
            case 1 -> {
                if (!shutdown) return;
                if (OverworldWeather.falloutWind(level, FIRST).x < .8 || second.contribution() <= 0) return;
                check(NuclearProgress.has(actor,"field/running") && first.contribution()>0 && first.inventory().getStackInSlot(0).isEmpty()
                        && second.inventory().getStackInSlot(0).isEmpty() && energy.getEnergyStored()<startEnergy,"scrubbers must spend power and media");
                purchase(actor,SKILL,POWER,1);
                aim(FIRST);
                phase = 10;
                return;
            }
            case 10 -> {
                phase = 1;
                points = 0;
                activate();
                check(points >= 36 && report != null && report.contains("Upwind: west.") && report.matches(".*Incoming: [^.]*\\bwest\\b[^.]*\\..*"), "upwind plume: " + report);
                TechLab.observed(report);
                purchase(actor,SKILL,POWER,2);
                actor.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(BuiltInRegistries.ITEM.get(NuclearProgress.ICON)));
            }
            case 2 -> {
                activate();
                first.measuredRemoval(0);
            }
            case 3 -> {
                if (first.measuredRemoval()<=0) { WorldRadiation.addLeak(level,WEST,.001); return; }
                check(zone(WEST).equals(List.of(first)) && zone(FIRST,first,second).equals(List.of(second)),"one upwind");
                purchase(actor,SKILL,POWER,3);
                actor.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.REDSTONE));
            }
            case 4 -> { activate(); aim(SECOND); }
            case 5 -> { activate(); first.measuredRemoval(0); second.measuredRemoval(0); }
            case 6 -> {
                if (ticks%100==55) TechLab.observed("zone=" + zone(WEST).size() + " first=" + first.measuredRemoval() + " second=" + second.measuredRemoval());
                if (zone(WEST).size()!=2 || first.measuredRemoval()<=0 || second.measuredRemoval()<=0) { WorldRadiation.addLeak(level,WEST,.001); return; }
                check(zone(FIRST,first,second).isEmpty(),"no double scrubbing");
                TechLab.observed("pair:850 two upwind scrubbers removed "+first.measuredRemoval()+" and "+second.measuredRemoval()+" energy "+energy.getEnergyStored());
                TechLab.finish();
            }
        }
        phase++;
    }

    void verify(boolean active, double heat) {
        check(active && heat < 700 && scout.hot && scout.rank == 1 && scout.coverage && Level.OVERWORLD.location().equals(scout.dimension),
                "before spike: active="+active+" heat="+heat+" survey="+scout.rank+" hot="+scout.hot+" rate="+WorldRadiation.rate(actor.serverLevel(),WEST));
        TechLab.observed("survey packet west of scrubbers, heat before spike "+heat);
    }

    void stillHot() {
        double rate = WorldRadiation.rate(actor.serverLevel(),WEST);
        check(rate > 0, "plume vanished with reactor");
        TechLab.observed("independent plume after SCRAM "+rate);
    }

    private void aim(BlockPos target) {
        actor.teleportTo(actor.server.overworld(), target.getX() - 2.5, 180, target.getZ() + .5, -90, 0);
    }

    private void activate() throws Exception {
        expectAction(actor, "nuclear:scrub");
        press(actor, "nuclear:scrub");
    }

    private List<RadiationScrubber> zone(BlockPos pos, RadiationScrubber... local) {
        var machines = new ArrayList<>(List.of(local));
        CleanRoom.route(actor.serverLevel(), new ChunkPos(pos), machines);
        return machines;
    }

    private void wind(float east) throws Exception {
        var anomaly = Class.forName("art.arcane.auram.weather.WeatherAnomaly");
        var constructor = anomaly.getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        var clear = OverworldWeather.class.getDeclaredMethod("clearAnomalies", ServerPlayer.class);
        clear.setAccessible(true);
        clear.invoke(null, actor);
        var add = OverworldWeather.class.getDeclaredMethod("addAnomaly", ServerPlayer.class, anomaly);
        add.setAccessible(true);
        var gust = constructor.newInstance(5, 5, 10, actor.level().getGameTime() + 3600, 0f, 0f, east, 0f);
        check((boolean) add.invoke(null, actor, gust), "No Atmos wind");
    }

    private RadiationScrubber place(BlockPos pos) {
        var block = BuiltInRegistries.BLOCK.get(NuclearProgress.itemId("radiation_scrubber"));
        actor.level().setBlockAndUpdate(pos, block.defaultBlockState());
        return (RadiationScrubber) actor.level().getBlockEntity(pos);
    }

    private ItemStack media() {
        return new ItemStack(BuiltInRegistries.ITEM.get(NuclearProgress.itemId("borax")));
    }

    private IEnergyStorage energy(RadiationScrubber machine) {
        return machine.getCapability(ForgeCapabilities.ENERGY, Direction.NORTH).orElseThrow(AssertionError::new);
    }

    private static final class Receiver {
        private ResourceLocation dimension;
        private ChunkPos source;
        private long window;
        private int rank = -1;
        private boolean coverage;
        private boolean hot;

        private void receive(Packet<?> packet) {
            if (!(packet instanceof ClientboundCustomPayloadPacket payload)
                    || !payload.getIdentifier().toString().equals("auram:weather")) return;
            var data = payload.getData();
            try {
                int type = data.readVarInt();
                if (type == 0) {
                    long next = data.readLong();
                    if (next != window) {
                        hot = false;
                        coverage = false;
                        window = next;
                    }
                    data.skipBytes(12);
                    boolean desert = data.isReadable() && data.readBoolean();
                    dimension = desert ? WeatherNetwork.ATUM.location()
                            : data.isReadable() ? data.readResourceLocation() : Level.OVERWORLD.location();
                    if (data.isReadable()) data.readBoolean();
                    if (data.isReadable()) data.readBoolean();
                    rank = data.isReadable() ? data.readUnsignedByte() : 0;
                } else if (type == 1 && window == data.readLong()) {
                    int column = data.readInt();
                    int row = data.readInt();
                    int count = WeatherNetwork.TILE_CELLS;
                    data.skipBytes(count * 4);
                    if (data.readableBytes() != count * 3) return;
                    coverage = true;
                    check(rank > 0, "Survey bytes without rank");
                    if (source == null || (source.x >> 4) != column || (source.z >> 4) != row) return;
                    int index = (source.z & 15) * 16 + (source.x & 15);
                    int reading = data.getUnsignedByte(data.readerIndex() + count + index);
                    int direction = data.getUnsignedByte(data.readerIndex() + count * 2 + index);
                    check(direction <= (rank > 1 ? 9 : 1), "Wind disclosed too early");
                    hot = reading > 0 && direction != 0;
                }
            } finally {
                data.release();
            }
        }
    }
}
