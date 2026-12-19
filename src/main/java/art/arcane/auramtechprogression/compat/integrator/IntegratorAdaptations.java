package art.arcane.auramtechprogression.compat.integrator;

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
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public final class IntegratorAdaptations {
    private static final Id SKILL = Id.parse(IntegratorProgress.SKILL.toString());

    private IntegratorAdaptations() {}

    public enum Perk {
        PRESS("press_momentum", "Press Momentum", "squeezer", "batch/manual_press",
                "Complete a manual press batch by landing on the Squeezer.", "+%d pressure steps on a valid landing", 1, 2, 3),
        RESIN("resin_tempering", "Resin Tempering", "drying_basin", "batch/manual_basin",
                "Cast a resin batch or personally collect the Basin result.", "%d%% of normal time on personally poured manual batches", 80, 66, 50),
        DRIVES("frugal_drives", "Frugal Drives", "mechanical_squeezer", "batch/powered_press",
                "Supply the input of a paid Mechanical Squeezer batch.", "%d%% of the configured FE per working tick on your inputs", 80, 64, 50),
        STROKES("timed_strokes", "Timed Strokes", "mechanical_drying_basin", "batch/powered_basin",
                "Supply a valid Mechanical Drying Basin batch or personally extract its completed result.", "%d%% of normal duration on personally supplied powered batches", 84, 68, 52),
        SURVEY("circuit_survey", "Circuit Survey", "wrench", "card/operator",
                "Author an operator card and add a Reader. Sneak and tap a loaded Logic Cable with the Wrench.",
                "Survey detail %d: parts, update settings, then network size and upkeep", 1, 2, 3);

        private final Id id;
        private final String name;
        private final Id item;
        private final String proof;
        private final String description;
        private final String lore;
        private final int[] benefits;

        Perk(String path, String name, String item, String proof, String description, String lore, int... benefits) {
            id = Id.of("auram", "integrator/" + path);
            this.name = name;
            this.item = Id.of("integrateddynamics", item);
            this.proof = proof;
            this.description = description;
            this.lore = lore;
            this.benefits = benefits;
        }

        private int atRank(int rank) {
            return rank <= 0 ? 0 : benefits[Math.min(rank, benefits.length) - 1];
        }
    }

    static void register(ContentRegistrar registrar) {
        var messages = MessageBundle.builder();
        for (Perk perk : Perk.values()) {
            String key = "adaptation." + perk.id.path().replace('/', '.');
            messages.message(key + ".name", perk.name);
            messages.message(key + ".description", perk.description);
            registrar.adaptation(SKILL, perk.id, () -> new IntegratorPerk(perk));
        }
        registrar.messages(messages.build());
        registrar.listener(new Unlocks());
    }

    public static int benefit(Player actor, Perk perk) {
        if (!(actor instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player) || !available(player, perk)) return 0;
        var profile = AuramAdapt.profile(player);
        if (profile == null || !AuramSkills.permits(profile, SKILL)) return 0;
        return AdaptApi.content().adaptation(perk.id)
                .map(adaptation -> perk.atRank(adaptation.getActiveLevel(profile.player()))).orElse(0);
    }

    private static boolean available(ServerPlayer player, Perk perk) {
        return IntegratorProgress.qualifies(player, perk.proof)
                && (perk != Perk.SURVEY || IntegratorProgress.has(player, "part/reader"));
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
                    reference.handle().displayClientMessage(Component.literal(perk.description), true);
                }
                return;
            }
        }
    }

    private static final class IntegratorPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private IntegratorPerk(Perk perk) {
            super(perk.id);
            this.perk = perk;
            registerConfiguration(RankedConfig.class);
            setIcon(Icon.item(perk.item).sprite(Id.of("auram", "gui/adaptation/" + perk.id.path())));
        }

        @Override
        public void addStats(int level, StatLines lines) {
            lines.addLore(perk.lore.formatted(perk.atRank(Math.max(1, level))));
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
