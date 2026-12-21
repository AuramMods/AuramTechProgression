package art.arcane.auramtechprogression.compat.pneumatics;

import art.arcane.auram.weather.OverworldWeather;
import art.arcane.auramprogression.visibility.AdaptActions;
import art.arcane.auramprogression.visibility.VisibilityAccess;
import art.arcane.auramprogression.visibility.VisibilityFields;
import me.desht.pneumaticcraft.common.item.PneumaticArmorItem;
import me.desht.pneumaticcraft.common.pneumatic_armor.CommonArmorHandler;
import me.desht.pneumaticcraft.common.pneumatic_armor.CommonUpgradeHandlers;
import me.desht.pneumaticcraft.common.pneumatic_armor.JetBootsStateTracker;
import me.desht.pneumaticcraft.common.upgrades.ModUpgrades;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import static art.arcane.auramtechprogression.compat.pneumatics.PneumaticsAdaptations.Perk.BOOTS;
import static net.minecraft.world.entity.EquipmentSlot.FEET;

final class JetTurn {
    private JetTurn() {}

    static void install() {
        AdaptActions.register(BOOTS.id.toString(), JetTurn::offer, JetTurn::use);
    }

    private static boolean equipped(ServerPlayer player) {
        if (player.onGround() || player.isPassenger() || player.isFallFlying() || player.isInWaterOrBubble()
                || !(player.getItemBySlot(FEET).getItem() instanceof PneumaticArmorItem)) return false;
        var armor = CommonArmorHandler.getHandlerForPlayer(player);
        return armor != null && armor.isArmorEnabled() && armor.isArmorReady(FEET) && !armor.isOnCooldown(FEET)
                && armor.isUpgradeEnabled(CommonUpgradeHandlers.jetBootsHandler)
                && armor.getUpgradeCount(FEET, ModUpgrades.JET_BOOTS.get()) > 0
                && JetBootsStateTracker.getTracker(player).getJetBootsState(player).isEnabled();
    }

    private static int side(ServerPlayer player, int rank) {
        if (rank < 2) return 0;
        if (player.getMainHandItem().is(Items.STICK)) return 1;
        return player.getOffhandItem().is(Items.STICK) ? -1 : 0;
    }

    private static Vec3 motion(ServerPlayer player, int rank, int side) {
        Vec3 look = player.getLookAngle();
        if (side != 0 || rank < 3 || !player.level().canSeeSky(player.blockPosition())) {
            return AirFlow.motion(look, side, Vec3.ZERO, 0);
        }
        var wind = OverworldWeather.falloutWind(player.serverLevel(), player.blockPosition());
        return AirFlow.motion(look, side, wind.normalize(), OverworldWeather.windPower(player.level(), player.blockPosition()));
    }

    private static AdaptActions.Offer offer(ServerPlayer player) {
        if (!equipped(player)) return null;
        int rank = BOOTS.rank(player);
        if (rank == 0) return null;
        int side = side(player, rank);
        String mode = side == -1 ? "kick left" : side == 1 ? "kick right" : motion(player, rank, side).lengthSqr() > 0 ? "ride gust" : "hover";
        var armor = CommonArmorHandler.getHandlerForPlayer(player);
        return new AdaptActions.Offer("Jet Turn · hold to " + mode + " · 100 mL/s", armor.hasMinPressure(FEET) && armor.getAir(FEET) >= 5);
    }

    static boolean use(ServerPlayer player, AdaptActions.Phase phase) {
        if (phase == AdaptActions.Phase.STOP || !equipped(player)) return false;
        int rank = BOOTS.rank(player);
        var armor = CommonArmorHandler.getHandlerForPlayer(player);
        int before = armor.getAir(FEET);
        if (rank == 0 || !armor.hasMinPressure(FEET) || before < 5) return false;
        var motion = motion(player, rank, side(player, rank));
        var area = player.getBoundingBox().expandTowards(motion);
        if (!VisibilityFields.loaded(player.serverLevel(), area) || !player.level().noCollision(player, area)
                || !VisibilityAccess.permits(player, BOOTS.id, player.position().add(motion))) return false;
        armor.addAir(FEET, -5);
        if (before - armor.getAir(FEET) != 5) return false;
        player.setDeltaMovement(motion);
        player.hurtMarked = true;
        player.fallDistance = 0;
        return true;
    }
}
