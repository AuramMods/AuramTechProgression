package art.arcane.auramtechprogression.compat.psionic;

import art.arcane.adapt.api.AdaptApi;
import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.asset.Icon;
import art.arcane.adapt.api.content.AdaptationConfig;
import art.arcane.adapt.api.content.SimpleAdaptation;
import art.arcane.adapt.api.content.StatLines;
import art.arcane.adapt.api.event.AdaptationLearnEvent;
import art.arcane.adapt.api.text.MessageBundle;
import art.arcane.adapt.mod.platform.entity.ModPlayerRef;
import art.arcane.adapt.platform.event.Handle;
import art.arcane.adapt.platform.value.Id;
import art.arcane.adapt.platform.value.Loc;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import art.arcane.auram.compat.adapt.LegacyUnlocks;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;

public final class PsionicAdaptations {
    private static final Id SKILL = Id.parse(PsionicProgress.SKILL.toString());

    private PsionicAdaptations() {}

    public enum Perk {
        FOCUS("efficient_focus", "Ghost Cast", "cad_assembly_iron", "cast/manual", "Cast from a CAD.",
                "Sneak-use these items with your CAD offhand. Previews cost no Psi.",
                "Use paper to trace the selected spell and see its target without firing.",
                "Use a book to freeze the trace. Use a feather to step through the results.",
                "Use a compass to move the ghost to your aim and check for misses."),
        RESERVE("reserve_tuning", "Emergency Bullet", "cad_battery_basic", "cad/reserve_used", "Assemble a CAD with a battery and spend reserve.",
                "Sneak-use with your CAD offhand. Only socketed Basic bullets qualify.",
                "Use gunpowder to bank the selected spell's full cost from the battery. Use flint to fire or a snowball to refund.",
                "Use redstone dust to toggle automatic fire on a 3-block fall or when burning.",
                "Select another bullet and use a repeater to bank a fallback if the first has no target. Reserve the higher cost."),
        CONSTRUCT("lingering_constructs", "Moving Geometry", "programmer", "construct/placed", "Conjure a block or light.",
                "Sneak-use with your CAD offhand. Conjurations keep their native expiry.",
                "Aim a stick at a creature to attach your last light. Stay within 32 blocks.",
                "Use a piston to slide your last platform one block where you point.",
                "Stand on your platform and use a lead to toggle a lift that follows the light."),
        REPAIR("psimetal_tempering", "Tool Memory", "psimetal_pickaxe", "cast/tool", "Trigger a Psimetal tool spell.",
                "Tap blocks with a Psimetal tool. Sneak-use with your CAD offhand and select a Basic bullet that reads Block Broken.",
                "Use an iron nugget to cast at the last hit for the normal Psi cost.",
                "Tap a second block to mark a line up to 16 blocks long.",
                "Use a gold nugget to cast down the line. Each block costs a full cast."),
        SENSOR("sensor_capacitor", "Event Horizon", "exosuit_sensor_trigger", "cast/sensor", "Trigger an Exosuit spell.",
                "Sneak-use with your CAD offhand to inspect or control Exosuit triggers.",
                "Use a clock to read the last sensor, damage, attacker and light level.",
                "Use an armor stand to replay the event on a dummy without firing or paying Psi.",
                "Use a torch to cycle a second requirement for Exosuit casts: low light, fire or none."),
        LOOP("loop_stabilizer", "Orbit", "spell_bullet_loop", "cast/loop_ended", "End a Loopcast after two successful pulses.",
                "Sneak-use with your CAD offhand, then Loopcast using Focal Point. Each pulse costs normal Psi.",
                "Sneak-use bamboo on a block up to 24 blocks away. A miss anchors 8 blocks ahead. Stay within 32 blocks. Clear with string.",
                "Sneak-use bamboo again to move each pulse one step between the marks.",
                "Sneak-use a rail to mark a minecart. The loop follows it while you ride a minecart within 8 blocks.");

        final Id id;
        private final String name;
        private final Id item;
        final String proof;
        private final String description;
        private final String unlock;
        private final String[] ranks;

        Perk(String path, String name, String item, String proof, String unlock, String description, String... ranks) {
            id = Id.of("auram", "psionic/" + path);
            this.name = name;
            this.item = Id.of("psi", item);
            this.proof = proof;
            this.description = description;
            this.unlock = "Unlock: " + unlock;
            this.ranks = ranks;
        }
    }

    static void register(ContentRegistrar registrar) {
        var messages = MessageBundle.builder();
        for (Perk perk : Perk.values()) {
            String key = "adaptation." + perk.id.path().replace('/', '.');
            messages.message(key + ".name", perk.name);
            messages.message(key + ".description", perk.description);
            registrar.adaptation(SKILL, perk.id, () -> new PsionicPerk(perk));
        }
        registrar.messages(messages.build());
        registrar.listener(new Unlocks());
    }

    static int rank(ServerPlayer player, Perk perk) {
        if (!GameplaySkillXp.eligible(player) || !player.isAlive() || !player.mayBuild() || !available(player, perk)) return 0;
        var profile = AuramAdapt.profile(player);
        if (profile == null || !AuramSkills.permits(profile, SKILL)) return 0;
        int learned = profile.skill(SKILL).adaptations().getOrDefault(perk.id, 0);
        return AdaptApi.content().adaptation(perk.id)
                .map(adaptation -> Math.min(Math.min(3, learned), adaptation.getActiveLevel(profile.player()))).orElse(0);
    }

    static boolean permits(ServerPlayer player, Perk perk, int required, BlockPos pos, boolean edit) {
        if (!pos.closerToCenterThan(player.position(), edit ? 32 : 72) || !PsiControls.permitted(player, pos, edit)
                || rank(player, perk) < required) return false;
        var ref = AuramAdapt.profile(player).player();
        var target = new Loc(ref.world(), pos.getX(), pos.getY(), pos.getZ());
        return AdaptApi.content().adaptation(perk.id).map(power -> power.getActiveInteractLevel(ref, target) >= required
                && (!edit || power.getActiveBlockPlaceLevel(ref, target) >= required
                && power.getActiveBlockBreakLevel(ref, target) >= required)).orElse(false);
    }

    private static boolean available(ServerPlayer player, Perk perk) {
        return LegacyUnlocks.eligible(player, perk.id, PsionicProgress.has(player, perk.proof))
                && (perk != Perk.RESERVE || PsionicProgress.has(player, "cad/battery"));
    }

    public static final class Unlocks {
        @Handle
        public void onLearn(AdaptationLearnEvent event) {
            if (!SKILL.equals(event.skill()) || event.forced()
                    || !(event.player() instanceof ModPlayerRef reference)) return;
            for (Perk perk : Perk.values()) {
                if (!perk.id.equals(event.adaptation())) continue;
                if (!available(reference.handle(), perk)) {
                    event.setCancelled(true);
                    reference.handle().displayClientMessage(Component.literal(perk.unlock), true);
                }
                return;
            }
        }
    }

    private static final class PsionicPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private PsionicPerk(Perk perk) {
            super(perk.id);
            this.perk = perk;
            registerConfiguration(RankedConfig.class);
            setIcon(Icon.item(perk.item).sprite(Id.of("auram", "gui/adaptation/" + perk.id.path())));
        }

        @Override
        public void addStats(int level, StatLines lines) {
            lines.addLore(perk.unlock);
            for (int index = 0; index < Math.max(1, Math.min(3, level)); index++) {
                lines.addLore("I".repeat(index + 1) + ": " + perk.ranks[index]);
            }
        }
    }

    public static final class RankedConfig extends AdaptationConfig {
        public RankedConfig() {
            initialCost = 1;
            baseCost = 2;
            maxLevel = 3;
        }
    }
}
