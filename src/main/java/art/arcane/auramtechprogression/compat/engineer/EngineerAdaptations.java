package art.arcane.auramtechprogression.compat.engineer;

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

public final class EngineerAdaptations {
    private static final Id SKILL = Id.parse(EngineerProgress.SKILL.toString());

    private EngineerAdaptations() {}

    public enum Perk {
        WIRE("line_surveyor", "Line Surveyor", "wirecoil_copper", "wire/connection",
                "Connect a real wire between two validated terminals.", "Your maximum wire span is %d%% longer", 20, 40, 60),
        COKE("coking_practice", "Coking Practice", "coal_coke", "work/coke_oven",
                "Complete a batch in your Coke Oven.", "New batches in your Coke Oven take %d%% fewer working ticks", 20, 40, 60),
        CLOCHE("glasshouse_timing", "Glasshouse Timing", "cloche", "work/cloche",
                "Grow a crop in your Garden Cloche.", "Each paid Cloche growth tick adds %d%% more progress", 30, 60, 90),
        SAMPLE("survey_drill_economy", "Survey Drill Economy", "sample_drill", "survey/sample",
                "Retrieve an actual Core Sample.", "Your Core Sample Drill uses %d%% less energy each work tick", 30, 50, 80),
        CHARGE("charge_controller", "Charge Controller", "charging_station", "work/charging_station",
                "Deliver power to equipment at your Charging Station.", "Your Charging Station requests %d%% more energy throughput", 30, 60, 100),
        DIESEL("diesel_metering", "Diesel Metering", "biodiesel_bucket", "work/diesel_generator",
                "Run your Diesel Generator under an electrical load.", "Your Diesel Generator uses %d%% less fuel per paid draw", 20, 40, 60);

        private final Id id;
        private final String name;
        private final Id item;
        private final String proof;
        private final String description;
        private final String lore;
        private final int[] benefits;

        Perk(String path, String name, String item, String proof, String description, String lore, int... benefits) {
            id = Id.of("auram", "engineer/" + path);
            this.name = name;
            this.item = Id.of(EngineerProgress.MOD, item);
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
            registrar.adaptation(SKILL, perk.id, () -> new EngineerPerk(perk));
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
        return EngineerProgress.has(player, perk.proof);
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

    private static final class EngineerPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private EngineerPerk(Perk perk) {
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
