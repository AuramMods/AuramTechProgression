package art.arcane.auramtechprogression.compat.enderio;

import art.arcane.auramtechprogression.compat.enderio.EnderAdaptations.Perk;
import art.arcane.auramtechprogression.mixin.enderio.progression.VialAccess;
import com.enderio.enderio.api.soul.SoulBoundUtils;
import com.enderio.enderio.content.tools.vials.SoulVialItem;
import com.enderio.enderio.integration.gamestages.StageFeature;
import com.enderio.enderio.integration.gamestages.StageRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem;

import java.util.Map;
import java.util.WeakHashMap;

final class LongShot {
    private record Flight(ItemEntity vial, Vec3 origin, ItemStack payload, boolean release) {}
    private static final Map<ServerPlayer, Flight> flights = new WeakHashMap<>();

    static void throwVial(RightClickItem event) {
        if (event.isCanceled() || event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer player)
                || !player.getOffhandItem().is(Items.BOW) || !(event.getItemStack().getItem() instanceof SoulVialItem)
                || flights.containsKey(player)) return;
        var held = event.getItemStack();
        boolean release = SoulBoundUtils.isBound(held);
        if (EnderAdaptations.benefit(player, Perk.BINDER) < (release ? 3 : 1) || !allowed(player, held, release)) return;
        var start = player.getEyePosition();
        var vial = new ItemEntity(player.level(), start.x, start.y, start.z, held.copyWithCount(1));
        vial.setDeltaMovement(player.getLookAngle().scale(1.5));
        vial.setPickUpDelay(35);
        vial.setTarget(player.getUUID());
        if (!player.level().addFreshEntity(vial)) return;
        held.shrink(1);
        flights.put(player, new Flight(vial, start, vial.getItem().copy(), release));
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    private static boolean allowed(ServerPlayer player, ItemStack vial, boolean release) {
        return StageRules.permitsItem(player, vial) && StageRules.permitsAction(player,
                release ? StageFeature.SOUL_SPAWNING : StageFeature.SOUL_CAPTURE);
    }

    static void clear(ServerPlayer player) {
        var flight = flights.remove(player);
        if (flight != null && flight.vial.isAlive()) flight.vial.setDefaultPickUpDelay();
    }

    static void tick(ServerPlayer player) {
        var flight = flights.get(player);
        if (flight == null) return;
        var vial = flight.vial;
        var level = player.serverLevel();
        var start = vial.position();
        var motion = vial.getDeltaMovement().add(0, -.04, 0);
        var end = start.add(motion).add(motion.normalize().scale(vial.getBbWidth() / 2));
        int rank = EnderAdaptations.benefit(player, Perk.BINDER);
        if (!vial.isAlive() || vial.level() != level || rank < (flight.release ? 3 : 1) || vial.tickCount > 30
                || end.distanceToSqr(flight.origin) > 576 || !ItemStack.matches(vial.getItem(), flight.payload)
                || !allowed(player, flight.payload, flight.release) || !EnderAdaptations.access(player, Perk.BINDER, BlockPos.containing(end))) {
            clear(player);
            return;
        }
        var hit = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, vial));
        if (!flight.release) {
            var contact = ProjectileUtil.getEntityHitResult(level, vial, start, hit.getLocation(),
                    vial.getBoundingBox().expandTowards(vial.getDeltaMovement()).inflate(.4), entity -> entity instanceof Mob && entity.isPickable());
            if (contact != null && contact.getEntity() instanceof Mob mob) {
                clear(player);
                if (mob instanceof OwnableEntity pet && pet.getOwnerUUID() != null || mob.isVehicle() || mob.isPassenger()
                        || mob.isLeashed() || !EnderAdaptations.access(player, Perk.BINDER, mob.blockPosition())) return;
                var caught = VialAccess.auram$catch(vial.getItem(), mob, player::sendSystemMessage);
                if (caught.isEmpty()) return;
                if (rank >= 2 && player.getMainHandItem().isEmpty()) {
                    vial.discard();
                    player.setItemInHand(InteractionHand.MAIN_HAND, caught.get());
                } else {
                    vial.setItem(caught.get());
                    vial.setDeltaMovement(Vec3.ZERO);
                    if (rank >= 2) vial.setPos(player.position());
                }
                EnderProgress.captured(player, BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()));
                return;
            }
        }
        if (hit.getType() == HitResult.Type.BLOCK) {
            clear(player);
            vial.setDeltaMovement(Vec3.ZERO);
            var pos = hit.getBlockPos().relative(hit.getDirection());
            if (flight.release && EnderAdaptations.access(player, Perk.BINDER, hit.getBlockPos())
                    && EnderAdaptations.access(player, Perk.BINDER, pos) && level.isEmptyBlock(pos)
                    && level.isEmptyBlock(pos.above())) {
                VialAccess.auram$release(level, vial.getItem(), hit.getDirection(), hit.getBlockPos(),
                        () -> vial.setItem(new ItemStack(flight.payload.getItem())));
            }
        }
    }
}
