package art.arcane.auramtechprogression.compat.psionic;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import vazkii.psi.api.spell.SpellContext;
import vazkii.psi.api.spell.PreSpellCastEvent;
import vazkii.psi.common.item.ItemLoopcastSpellBullet;

import java.util.UUID;

import static art.arcane.auramtechprogression.compat.psionic.PsiControls.tell;
import static art.arcane.auramtechprogression.compat.psionic.PsionicAdaptations.Perk.LOOP;

public final class Orbit {
    private UUID cart;
    private Vec3 first;
    private Vec3 second;

    void use(ServerPlayer player, Item item, int rank) {
        if (item == Items.STRING) {
            first = second = null;
            cart = null;
            tell(player, "Orbit cleared.");
        } else if (item == Items.RAIL && rank >= 3) {
            var target = PsiControls.target(player, AbstractMinecart.class::isInstance);
            if (target == null || !PsionicAdaptations.permits(player, LOOP, 3, target.blockPosition(), true)) return;
            cart = target.getUUID();
            first = second = null;
            tell(player, "Ride a minecart within 8 blocks of the marked cart.");
        } else if (item == Items.BAMBOO) {
            var point = PsiControls.aim(player);
            if (!PsionicAdaptations.permits(player, LOOP, 1, BlockPos.containing(point), true)) return;
            cart = null;
            if (first != null && second == null && rank >= 2) second = point;
            else {
                first = point;
                second = null;
            }
            tell(player, (second == null ? "Anchor: " : "Turnaround: ") + BlockPos.containing(point).toShortString());
        }
    }

    static void start(PreSpellCastEvent event) {
        if (event.getBullet().getItem() instanceof ItemLoopcastSpellBullet && !anchor(event.getContext())) event.setCanceled(true);
    }

    public static boolean anchor(SpellContext context) {
        if (!(context.caster instanceof ServerPlayer player)) return true;
        var orbit = PsiControls.session(player).orbit;
        if (orbit.first == null && orbit.cart == null) return true;
        int required = orbit.cart != null ? 3 : orbit.second != null ? 2 : 1;
        if (PsionicAdaptations.rank(player, LOOP) < required) return true;
        var point = orbit.first;
        if (orbit.cart != null) {
            if (!(player.serverLevel().getEntity(orbit.cart) instanceof AbstractMinecart target) || !target.isAlive()
                    || !(player.getVehicle() instanceof AbstractMinecart) || player.distanceToSqr(target) > 64) return false;
            point = target.position();
        } else if (orbit.second != null) {
            int length = Math.max(1, (int) Math.ceil(orbit.first.distanceTo(orbit.second)));
            int step = Math.floorMod(context.loopcastIndex, length * 2);
            point = orbit.first.lerp(orbit.second, 1 - Math.abs(step - length) / (double) length);
        }
        if (!PsionicAdaptations.permits(player, LOOP, required, BlockPos.containing(point), true)) return false;
        var marker = new Marker(EntityType.MARKER, player.level());
        marker.moveTo(point.x, point.y, point.z, player.getYRot(), player.getXRot());
        context.setFocalPoint(marker);
        return true;
    }
}
