package art.arcane.auramtechprogression.compat.projectred;

import codechicken.multipart.api.part.MultiPart;
import codechicken.multipart.block.BlockMultipart;
import codechicken.multipart.block.TileMultipart;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.Protection;
import mrtjp.projectred.api.IScrewdriver;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;

import static art.arcane.auramtechprogression.compat.projectred.ElectricianAdaptations.Perk;

final class ElectricianControls {
    private ElectricianControls() {}

    static void install() {
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST, ElectricianControls::block);
        bus.addListener(EventPriority.LOWEST, ElectricianControls::air);
        bus.addListener(ElectricianControls::tick);
    }

    static void tell(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text));
    }

    static boolean permitted(ServerPlayer player, BlockPos pos, boolean edit) {
        var level = player.serverLevel();
        return level.isInWorldBounds(pos) && level.hasChunkAt(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.mayInteract(player, pos) && (!ModList.get().isLoaded("ftbchunks") || Claims.allows(player, pos, edit));
    }

    private static final class Claims {
        static boolean allows(ServerPlayer player, BlockPos pos, boolean edit) {
            var api = FTBChunksAPI.api();
            return api.isManagerLoaded() && !api.getManager().shouldPreventInteraction(player, InteractionHand.MAIN_HAND,
                    pos, edit ? Protection.EDIT_BLOCK : Protection.INTERACT_BLOCK, null);
        }
    }

    static boolean nearby(ServerPlayer player, MultiPart part, Perk power, int needed) {
        return part.hasTile() && part.level() == player.level() && part.pos().closerToCenterThan(player.position(), 32)
                && ElectricianAdaptations.at(player, power, part.pos()) >= needed
                && player.level().getBlockEntity(part.pos()) == part.tile() && part.tile().getPartList().contains(part);
    }

    private static void block(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !event.getEntity().isShiftKeyDown()
                || event.getUseItem() == Event.Result.DENY || event.getUseBlock() == Event.Result.DENY
                || !event.getEntity().canReach(event.getPos(), 0) || !event.getLevel().hasChunkAt(event.getPos())) return;
        var held = event.getItemStack();
        var off = event.getEntity().getOffhandItem();
        var id = ElectricianProgress.id(held);
        var pos = event.getPos();
        var tile = event.getLevel().getBlockEntity(pos);
        Perk power;
        if (held.getItem() instanceof IScrewdriver && (off.is(Items.REDSTONE)
                || ElectricianProgress.id(off).getNamespace().equals("projectred_integration"))) power = Perk.SERVICE;
        else if (id.getNamespace().equals("projectred_fabrication")) {
            power = switch (id.getPath()) {
                case "photomask_set" -> Perk.PLOT;
                case "valid_die" -> Perk.ETCH;
                case "fabricated_gate" -> Perk.PACKAGE;
                default -> null;
            };
            if (power == null) return;
        } else if (id.getNamespace().equals("projectred_expansion") && PocketRemote.battery(held)) power = Perk.CHARGE;
        else return;
        if (!(tile instanceof TileMultipart) && (power != Perk.CHARGE || !event.getLevel().getBlockState(pos).is(net.minecraft.world.level.block.Blocks.LEVER))) return;
        if (event.getLevel().isClientSide && (power == Perk.CHARGE || power == Perk.ETCH)) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var hit = tile instanceof TileMultipart ? BlockMultipart.retracePart(player.level(), pos, player) : null;
        var part = hit == null ? null : hit.part;
        int rank = ElectricianAdaptations.at(player, power, pos);
        if (rank == 0) return;
        boolean used = switch (power) {
            case SERVICE -> LiveBypass.use(player, part, rank);
            case CHARGE -> PocketRemote.link(player, part, pos, rank);
            case PLOT, ETCH, PACKAGE -> Fabrication.use(player, part, power, rank);
            default -> false;
        };
        if (used) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
        }
    }

    private static void air(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getHand() != InteractionHand.MAIN_HAND) return;
        var stack = event.getItemStack();
        var id = ElectricianProgress.id(stack).toString();
        if (id.equals("projectred_fabrication:valid_die")) {
            int rank = ElectricianAdaptations.rank(player, Perk.ETCH);
            if (rank <= 0) return;
            Fabrication.replay(player, rank);
        } else if (id.startsWith("projectred_expansion:") && PocketRemote.battery(stack)) {
            int rank = ElectricianAdaptations.rank(player, Perk.CHARGE);
            if (rank <= 0) return;
            PocketRemote.use(player, rank);
        } else return;
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    private static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mods = ModList.get();
        if (mods.isLoaded("projectred_integration")) LiveBypass.tick(event.getServer());
        if (mods.isLoaded("projectred_transmission")) GridTrace.tick(event.getServer());
        if (mods.isLoaded("projectred_expansion")) PocketRemote.tick(event.getServer());
        if (mods.isLoaded("projectred_fabrication")) Fabrication.tick(event.getServer());
    }
}
