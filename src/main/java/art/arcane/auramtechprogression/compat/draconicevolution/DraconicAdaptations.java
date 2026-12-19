package art.arcane.auramtechprogression.compat.draconicevolution;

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
import net.minecraft.world.entity.LivingEntity;

public final class DraconicAdaptations {
    private static final Id SKILL = Id.parse(DraconicProgress.SKILL.toString());

    private DraconicAdaptations() {}

    public enum Perk {
        FUSION("fusion_timing", "Fusion Timing", "crafting_core", "fusion/paid",
                "Complete a manual fusion. Your subsequent crafts spend less time in the final fusion phase.",
                "%d%% shorter final fusion phase", 20, 36, 50),
        LINK("efficient_link", "Efficient Link", "item_wyvern_energy_link", "energy/link_charge",
                "Charge equipment through an installed Energy Link. Your personal links then need less OP to stay connected.",
                "%d%% less OP for link maintenance", 16, 30, 44),
        BOW("efficient_release", "Efficient Release", "wyvern_bow", "tool/bow",
                "Fire a paid shot with a modular bow. Future shots use less OP.",
                "%d%% lower bow OP use", 16, 30, 44),
        SHIELD("shield_recovery", "Shield Recovery", "item_wyvern_shield_control", "tool/shield",
                "Take a hit to an equipped modular shield and let its charge begin recovering. Future shield recovery starts sooner.",
                "%d%% shorter shield recharge cooldown", 16, 30, 44),
        PEARL("pearl_reserve", "Pearl Reserve", "advanced_dislocator", "transport/blink",
                "Blink with a fueled Advanced Dislocator. Future blink pearls give you more jumps.",
                "+%d blinks per newly spent pearl", 1, 2, 3);

        private final Id id;
        private final String name;
        private final Id item;
        private final String proof;
        private final String description;
        private final String lore;
        private final int[] benefits;

        Perk(String path, String name, String item, String proof, String description, String lore, int... benefits) {
            id = Id.of("auram", "draconic/" + path);
            this.name = name;
            this.item = Id.of("draconicevolution", item);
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
            registrar.adaptation(SKILL, perk.id, () -> new DraconicPerk(perk));
        }
        registrar.messages(messages.build());
        registrar.listener(new Unlocks());
    }

    public static int benefit(LivingEntity actor, Perk perk) {
        if (!(actor instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)
                || !DraconicProgress.has(player, perk.proof)) return 0;
        var profile = AuramAdapt.profile(player);
        if (profile == null || !AuramSkills.permits(profile, SKILL)) return 0;
        return AdaptApi.content().adaptation(perk.id)
                .map(adaptation -> perk.atRank(adaptation.getActiveLevel(profile.player()))).orElse(0);
    }

    public static long reduced(long original, int percent) {
        return original <= 0 || percent <= 0 ? original
                : Math.max(1L, original - (original / 100 * percent + original % 100 * percent / 100));
    }

    public static final class Unlocks {
        @Handle
        public void onLearn(AdaptationLearnEvent event) {
            if (!SKILL.equals(event.skill()) || event.forced()
                    || !(event.player() instanceof ModPlayerRef reference)) return;
            for (Perk perk : Perk.values()) {
                if (!perk.id.equals(event.adaptation())) continue;
                if (!DraconicProgress.has(reference.handle(), perk.proof)) {
                    event.setCancelled(true);
                    reference.handle().displayClientMessage(Component.literal(perk.description), true);
                }
                return;
            }
        }
    }

    private static final class DraconicPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private DraconicPerk(Perk perk) {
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
