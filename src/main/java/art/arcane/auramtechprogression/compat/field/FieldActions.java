package art.arcane.auramtechprogression.compat.field;

import art.arcane.auramprogression.visibility.AdaptActions;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.ModList;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import java.util.function.Supplier;

public abstract class FieldActions {
    public record Action(String label, Runnable use) {}

    protected abstract Action action(ServerPlayer player);
    protected abstract void tick(ServerPlayer player);

    protected static <Session extends FieldActions> Function<ServerPlayer, Session> install(String id, Supplier<Session> create) {
        Map<ServerPlayer, Session> sessions = new WeakHashMap<>();
        AdaptActions.register(id, player -> {
            var action = sessions.computeIfAbsent(player, ignored -> create.get()).action(player);
            return action == null ? null : new AdaptActions.Offer(action.label, true);
        }, (player, phase) -> {
            if (phase != AdaptActions.Phase.START) return false;
            var action = sessions.computeIfAbsent(player, ignored -> create.get()).action(player);
            if (action == null) return false;
            action.use.run();
            return true;
        });
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener((TickEvent.PlayerTickEvent event) -> {
            if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
            if (!player.isAlive()) sessions.remove(player);
            var session = sessions.get(player);
            if (session != null) session.tick(player);
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> sessions.remove(event.getEntity()));
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> sessions.remove(event.getEntity()));
        bus.addListener((PlayerEvent.Clone event) -> sessions.remove(event.getOriginal()));
        return player -> sessions.computeIfAbsent(player, ignored -> create.get());
    }

    public static BlockHitResult block(ServerPlayer player, boolean fluid) {
        var hit = player.pick(player.getBlockReach(), 1, fluid);
        return hit instanceof BlockHitResult target && target.getType() == HitResult.Type.BLOCK ? target : null;
    }

    public static Entity entity(ServerPlayer player) {
        var start = player.getEyePosition();
        var end = player.pick(player.getBlockReach(), 1, false).getLocation();
        var area = player.getBoundingBox().expandTowards(end.subtract(start)).inflate(1);
        var hit = ProjectileUtil.getEntityHitResult(player, start, end, area,
                target -> target.isPickable() && target.isAlive() && !target.isSpectator(), start.distanceToSqr(end));
        return hit != null && player.canReach(hit.getEntity(), 0) ? hit.getEntity() : null;
    }

    public static boolean permitted(ServerPlayer player, BlockPos pos, boolean edit) {
        var level = player.serverLevel();
        return level.hasChunkAt(pos) && level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(player, pos)
                && (!ModList.get().isLoaded("ftbchunks") || Claims.allows(player, pos, edit));
    }

    private static final class Claims {
        static boolean allows(ServerPlayer player, BlockPos pos, boolean edit) {
            var api = FTBChunksAPI.api();
            return api.isManagerLoaded() && !api.getManager().shouldPreventInteraction(player, InteractionHand.MAIN_HAND,
                    pos, edit ? Protection.EDIT_BLOCK : Protection.INTERACT_BLOCK, null);
        }
    }

    public static void tell(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text));
    }
}
