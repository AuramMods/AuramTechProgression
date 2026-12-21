package art.arcane.auramtechprogression.compat.psionic;

import art.arcane.auram.compat.adapt.GameplaySkillXp;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import vazkii.psi.api.PsiAPI;
import vazkii.psi.api.spell.EnumSpellStat;
import vazkii.psi.api.spell.LoopcastEndEvent;
import vazkii.psi.api.spell.SpellContext;
import vazkii.psi.api.spell.SpellPiece;
import vazkii.psi.common.entity.EntitySpellCharge;
import vazkii.psi.common.entity.EntitySpellCircle;
import vazkii.psi.common.entity.EntitySpellGrenade;
import vazkii.psi.common.entity.EntitySpellMine;
import vazkii.psi.common.entity.EntitySpellProjectile;
import vazkii.psi.common.item.armor.ItemPsimetalArmor;

import java.util.Map;
import java.util.WeakHashMap;

public final class PsionicSpells {
    private static final String SOURCE_RECORDED = "auram:psionic_cast_recorded";
    private static final Map<ServerPlayer, Integer> LOOP_PULSES = new WeakHashMap<>();

    private PsionicSpells() {}

    public static void itemProgrammed(Player actor, boolean drive) {
        if (actor instanceof ServerPlayer player) {
            PsionicProgress.work(player, drive ? "program/drive" : "program/imprinted", drive ? 8 : 12, "programming", 0, 0);
        }
    }

    public static void pieceCompleted(SpellContext context, SpellPiece piece, Object result) {
        if (context.customData.containsKey("auram:prepared")) return;
        if (piece.registryKey == null || !piece.registryKey.getNamespace().equals("psi")) return;
        String name = piece.registryKey.getPath();
        if (name.equals("trick_debug") || name.equals("trick_debug_spamless")) {
            completed(context, "exercise/debug", 8, false);
        }
        if (context.caster instanceof ServerPlayer player && (result != null || piece.getPieceType().isTrick())) {
            var group = PsiAPI.getGroupForPiece(piece.getClass());
            if (group != null) PsionicProgress.study(player, group.getPath());
        }
    }

    public static void completed(SpellContext context, String milestone, int first, boolean paidEffect) {
        if (context.customData.containsKey("auram:prepared")) return;
        if (!(context.caster instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)
                || context.focalPoint == null || context.focalPoint.level() != player.level()) return;

        boolean paid = paidEffect && context.cspell != null && context.cspell.metadata.getStat(EnumSpellStat.COST) > 0;
        if (context.customData.putIfAbsent("auram:psionic/" + milestone, Boolean.TRUE) == null) {
            PsionicProgress.work(player, milestone, first, "practical_spells", paid ? 2 : 0, 34);
        }
        String source = source(context);
        if (!paid && (source.equals("cast/manual") || source.equals("cast/loop"))) return;
        if (context.customData.putIfAbsent(SOURCE_RECORDED, Boolean.TRUE) != null) return;
        PsionicProgress.work(player, source, 14, "casting", paid ? 1 : 0, 26);
        if (paid && source.equals("cast/loop")) LOOP_PULSES.merge(player, 1, Integer::sum);
    }

    public static void loopEnded(LoopcastEndEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        Integer completed = LOOP_PULSES.remove(player);
        if (completed != null && completed >= 2 && event.getLoopcastAmount() >= 2 && !event.getPlayerData().isOverflowed()) {
            PsionicProgress.work(player, "cast/loop_ended", 12, "casting", 0, 0);
        }
    }

    private static String source(SpellContext context) {
        if (context.tool.getItem() instanceof ItemPsimetalArmor) return "cast/sensor";
        if (!context.tool.isEmpty()) return "cast/tool";
        if (context.focalPoint instanceof EntitySpellMine) return "cast/mine";
        if (context.focalPoint instanceof EntitySpellCharge) return "cast/charge";
        if (context.focalPoint instanceof EntitySpellGrenade) return "cast/grenade";
        if (context.focalPoint instanceof EntitySpellProjectile) return "cast/projectile";
        if (context.focalPoint instanceof EntitySpellCircle) return "cast/circle";
        if (context.loopcastIndex > 0) return "cast/loop";
        return "cast/manual";
    }
}
