package art.arcane.auramtechprogression.compat.satiscraftory;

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

public final class OptimizationAdaptations {
    private static final Id SKILL = Id.parse(OptimizationProgress.SKILL.toString());

    private OptimizationAdaptations() {}

    public enum Perk {
        THERMAL("thermal_tuning", "Thermal Tuning", "smelter", "machine/smelter",
                "Use a real owned Smelter recipe with accepted output.", "Save %d%% of the native RF for a paid smelt", 10, 20, 30),
        EFFICIENT("efficient_assembly", "Efficient Assembly", "constructor", "machine/craft",
                "Finish a paid recipe in a crafter you placed.", "Save %d%% of the native recipe power cost", 10, 20, 30),
        STAGING("production_staging", "Production Staging", "assembler", "machine/multistage",
                "Complete a recipe in your own Assembler or Manufacturer.", "Stage up to %d recipe batches per ingredient type", 3, 4, 5),
        SALVAGE("cargo_salvager", "Cargo Salvager", "conveyor_2", "belt/pickup",
                "Pick up actual cargo from a live conveyor.", "Recover up to %d cargo units on a clean personal dismantle", 1, 2, 3),
        RELEASE("quick_release", "Quick Release", "conveyor_3", "belt/dismantle",
                "Dismantle an actual placed conveyor by hand.", "Increase native conveyor dismantle progress by %d%%", 20, 40, 60),
        READOUT("routing_readout", "Routing Readout", "smart_splitter", "route/smart",
                "Run a paid item transfer through your Smart Splitter.", "Show routing information up to detail level %d", 1, 2, 3);

        private final Id id;
        private final String name;
        private final Id item;
        private final String proof;
        private final String description;
        private final String lore;
        private final int[] benefits;

        Perk(String path, String name, String item, String proof, String description, String lore, int... benefits) {
            id = Id.of("auram", "optimization/" + path);
            this.name = name;
            this.item = Id.of(OptimizationProgress.MOD, item);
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
            registrar.adaptation(SKILL, perk.id, () -> new OptimizationPerk(perk));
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
        return OptimizationProgress.has(player, perk.proof);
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

    private static final class OptimizationPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private OptimizationPerk(Perk perk) {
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
