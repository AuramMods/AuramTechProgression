package art.arcane.auramtechprogression.compat.psionic;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import vazkii.psi.api.exosuit.PsiArmorEvent;
import vazkii.psi.api.spell.PreSpellCastEvent;
import vazkii.psi.api.spell.SpellCastEvent;
import vazkii.psi.common.item.armor.ItemPsimetalArmor;

import static art.arcane.auramtechprogression.compat.psionic.PsiControls.tell;

final class EventHorizon {
    private record Reading(String sensor, double damage, String attacker, int light, int index, ItemStack bullet, ItemStack armor) {}
    private Reading last;
    private String required = PsiArmorEvent.NONE;

    private static int light(ServerPlayer player) {
        return player.level().getLightEngine().getRawBrightness(player.blockPosition(), 0);
    }

    static void require(PreSpellCastEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || !(event.getContext().tool.getItem() instanceof ItemPsimetalArmor armor)) return;
        var required = PsiControls.session(player).sensors.required;
        if (required.equals(PsiArmorEvent.NONE) || PsionicAdaptations.rank(player, PsionicAdaptations.Perk.SENSOR) < 3) return;
        if (required.equals(armor.getTrueEvent(event.getContext().tool)) || (required.equals(PsiArmorEvent.LOW_LIGHT)
                ? light(player) != 0 : !player.isOnFire())) event.setCanceled(true);
    }

    void record(ServerPlayer player, ItemPsimetalArmor armor, SpellCastEvent event) {
        var context = event.context;
        last = new Reading(armor.getTrueEvent(context.tool), context.damageTaken,
                context.attackingEntity == null ? "none" : context.attackingEntity.getName().getString(), light(player),
                context.loopcastIndex, event.bullet.copy(), context.tool.copy());
    }

    void use(ServerPlayer player, ItemStack cad, Item item, int rank) {
        if (item == Items.TORCH && rank >= 3) {
            required = switch (required) {
                case PsiArmorEvent.NONE -> PsiArmorEvent.LOW_LIGHT;
                case PsiArmorEvent.LOW_LIGHT -> PsiArmorEvent.ON_FIRE;
                default -> PsiArmorEvent.NONE;
            };
            tell(player, "Second sensor: " + required.substring(10) + ". Choose a different primary sensor.");
        } else if (last == null) tell(player, "No Exosuit event recorded yet.");
        else if (item == Items.CLOCK) tell(player, last.sensor.substring(10) + ": " + last.damage + " damage, attacker: " + last.attacker + ", light: " + last.light);
        else if (item == Items.ARMOR_STAND && rank >= 2) {
            var context = PsiControls.context(player, cad, last.bullet);
            if (context == null) return;
            var pos = PsiControls.aim(player);
            var dummy = new ArmorStand(player.level(), pos.x, pos.y, pos.z);
            context.damageTaken = last.damage;
            context.attackingEntity = dummy;
            context.attackedEntity = dummy;
            context.tool = last.armor.copy();
            context.setFocalPoint(dummy).setLoopcastIndex(last.index);
            tell(player, "Dummy replay: " + last.damage + " damage.");
            GhostCast.trace(context, dummy).show(player);
        }
    }
}
