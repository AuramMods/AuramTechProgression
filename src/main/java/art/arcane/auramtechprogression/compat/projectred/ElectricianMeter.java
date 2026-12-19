package art.arcane.auramtechprogression.compat.projectred;

import art.arcane.auram.compat.adapt.GameplaySkillXp;
import codechicken.lib.vec.Rotation;
import codechicken.multipart.api.part.MultiPart;
import codechicken.multipart.api.part.redstone.RedstonePart;
import codechicken.multipart.block.BlockMultipart;
import codechicken.multipart.block.TileMultipart;
import mrtjp.projectred.api.IBundledEmitter;
import mrtjp.projectred.api.ProjectRedAPI;
import mrtjp.projectred.core.part.IConnectableFacePart;
import mrtjp.projectred.core.part.IRedwireEmitter;
import mrtjp.projectred.core.tile.BasePoweredBlockEntity;
import mrtjp.projectred.core.power.IPowerConnectable;
import mrtjp.projectred.expansion.tile.BatteryBoxBlockEntity;
import mrtjp.projectred.illumination.tile.IllumarSmartLampBlockEntity;
import mrtjp.projectred.integration.part.GatePart;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ElectricianMeter {
    private static final ResourceLocation METER = ResourceLocation.fromNamespaceAndPath("projectred_core", "multimeter");

    private ElectricianMeter() {}

    static void install() {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, ElectricianMeter::use);
    }

    private static void use(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled() || event.getUseItem() == Event.Result.DENY
                || !(event.getEntity() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)
                || !METER.equals(ElectricianProgress.id(event.getItemStack()))) return;
        BlockPos pos = event.getPos();
        var level = player.serverLevel();
        if (!level.hasChunkAt(pos) || !level.mayInteract(player, pos)) return;

        var blockState = level.getBlockState(pos);
        BlockEntity tile = level.getBlockEntity(pos);
        MultiPart part = null;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(blockState.getBlock());
        Component name = blockState.getBlock().getName();
        if (tile instanceof TileMultipart) {
            var trace = BlockMultipart.retracePart(level, pos, player);
            if (trace == null) return;
            part = trace.part;
            id = part.getType().getRegistryName();
            if (!ElectricianProgress.projectRed(id)) return;
            ItemStack stack = part.getCloneStack(trace);
            if (!stack.isEmpty()) name = stack.getHoverName();
        }
        if (!ElectricianProgress.projectRed(id)) return;

        int rank = ElectricianAdaptations.benefit(player, ElectricianAdaptations.Perk.SURVEY);
        Direction face = event.getFace() == null ? Direction.UP : event.getFace();
        List<Component> readings = measure(player, pos, face, tile, part, id, rank);
        if (readings.isEmpty()) return;

        MutableComponent response = Component.translatable("auram.electrician.meter", name).withStyle(ChatFormatting.GOLD);
        for (int i = 0; i < readings.size(); i++) {
            response.append(Component.literal(i == 0 ? "  " : "  ·  ").withStyle(ChatFormatting.GRAY));
            response.append(readings.get(i).copy().withStyle(ChatFormatting.WHITE));
        }
        player.sendSystemMessage(response);
        event.setCancellationResult(InteractionResult.CONSUME);
        event.setCanceled(true);
    }

    static List<Component> measure(ServerPlayer player, BlockPos pos, Direction face, BlockEntity tile,
                                   MultiPart part, ResourceLocation id, int rank) {
        var level = player.serverLevel();
        var readings = new ArrayList<Component>();
        String module = id.getNamespace();
        String path = id.getPath();
        Object target = part == null ? tile : part;
        int mounting = part instanceof IConnectableFacePart flat ? flat.getSide() : -1;
        boolean surface = mounting >= 0 && (mounting >> 1) == (face.ordinal() >> 1);
        int port = mounting < 0 || surface ? face.ordinal() : Rotation.rotationTo(mounting, face.ordinal());
        int redstone = part == null ? level.getBestNeighborSignal(pos) : 0;
        if (part instanceof RedstonePart circuit) {
            redstone = circuit.weakPowerLevel(face.ordinal());
            if (surface) {
                for (int r = 0; r < 4; r++) redstone = Math.max(redstone, circuit.weakPowerLevel(Rotation.rotateSide(mounting, r)));
            }
        }
        int wireStrength = 0;
        if (part instanceof IRedwireEmitter wire) {
            if (surface) {
                for (int r = 0; r < 4; r++) wireStrength = Math.max(wireStrength, wire.getRedwireSignal(r) & 255);
            } else {
                wireStrength = wire.getRedwireSignal(port) & 255;
            }
            readings.add(Component.translatable("auram.electrician.meter.wire", wireStrength));
        } else if (part instanceof RedstonePart || part == null) {
            readings.add(Component.translatable("auram.electrician.meter.redstone", redstone));
        }

        byte[] bundled = null;
        if (target instanceof IBundledEmitter emitter) {
            if (surface) {
                byte[] merged = new byte[16];
                for (int r = 0; r < 4; r++) {
                    byte[] fromPort = emitter.getBundledSignal(r);
                    if (fromPort == null) continue;
                    for (int i = 0; i < merged.length && i < fromPort.length; i++) {
                        if ((fromPort[i] & 255) > (merged[i] & 255)) merged[i] = fromPort[i];
                    }
                    bundled = merged;
                }
            } else {
                bundled = emitter.getBundledSignal(port);
            }
        }
        if (module.equals("projectred_illumination") && path.equals("illumar_smart_lamp")
                && tile instanceof IllumarSmartLampBlockEntity lamp) bundled = lamp.getSignal();
        if (part == null && bundled == null && ProjectRedAPI.transmissionAPI != null
                && level.hasChunkAt(pos.relative(face))) {
            bundled = ProjectRedAPI.transmissionAPI.getBundledInput(level, pos, face);
        }
        int channels = 0;
        if (bundled != null) {
            List<String> active = new ArrayList<>();
            for (int i = 0; i < bundled.length && i < 16; i++) {
                int strength = bundled[i] & 255;
                if (strength <= 0) continue;
                channels++;
                if (rank > 0) active.add(net.minecraft.world.item.DyeColor.byId(i).getName().replace('_', ' ') + " " + strength);
            }
            readings.add(Component.translatable("auram.electrician.meter.channels", channels));
            if (!active.isEmpty()) readings.add(Component.literal(String.join(", ", active)));
        }

        if (rank >= 2 && ModList.get().isLoaded("projectred_integration") && part instanceof GatePart gate) {
            readings.add(Component.translatable("auram.electrician.meter.gate", Direction.from3DDataValue(gate.getSide()).getName(),
                    gate.getRotation() * 90, gate.shape(), Integer.toHexString(gate.getConnMap()).toUpperCase(Locale.ROOT)));
        }
        if (target instanceof BasePoweredBlockEntity machine) {
            readings.add(Component.translatable(machine.canConductorWork()
                    ? "auram.electrician.meter.ready" : "auram.electrician.meter.low"));
        }
        if (target instanceof IPowerConnectable source) {
            var conductor = source.getConductor(face.ordinal());
            if (conductor != null) {
                double voltage = conductor.getVoltage();
                if (rank >= 3) {
                    readings.add(Component.translatable("auram.electrician.meter.conductor",
                            String.format(Locale.ROOT, "%.1f", voltage),
                            String.format(Locale.ROOT, "%.2f", conductor.getCurrent())));
                }
                if (path.equals("electrotine_generator") && voltage > 1.0) receipt(player, "power/generator");
                if (module.equals("projectred_expansion") && path.equals("battery_box")
                        && tile instanceof BatteryBoxBlockEntity box && box.getPowerStored() > 0) receipt(player, "power/storage");
            }
        }
        if (module.equals("projectred_illumination")) {
            int light = part == null ? level.getBlockState(pos).getLightEmission(level, pos) : part.getLightEmission();
            readings.add(Component.translatable("auram.electrician.meter.light", light));
            if (light > 0) receipt(player, "lamp/checked");
            if (path.equals("illumar_smart_lamp") && light > 0 && channels > 0) receipt(player, "lamp/smart");
        }
        if (module.equals("projectred_expansion") && tile != null) {
            String commissioned = tile.getPersistentData().getString("auram.electrician.commissioned");
            if (!commissioned.isEmpty()) {
                readings.add(Component.translatable("auram.electrician.meter.commissioned"));
                receipt(player, commissioned);
            }
        }
        if (module.equals("projectred_integration") || module.equals("projectred_transmission")
                || part != null && module.equals("projectred_fabrication")) {
            ElectricianProgress.work(player, "meter/circuit", 10, "diagnostics", 1, 12);
            if (redstone > 0 || channels > 0 || wireStrength > 0) {
                receipt(player, "signal/" + id);
            }
        }
        return readings;
    }

    private static void receipt(ServerPlayer player, String key) {
        ElectricianProgress.work(player, key, 12, key, 0, 0);
    }
}
