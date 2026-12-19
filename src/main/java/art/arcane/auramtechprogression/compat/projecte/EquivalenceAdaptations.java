package art.arcane.auramtechprogression.compat.projecte;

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

public final class EquivalenceAdaptations {
    private static final Id SKILL = Id.parse(EquivalenceProgress.SKILL.toString());

    private EquivalenceAdaptations() {}

    public enum Perk {
        LEDGER("ledger_scholar", "Ledger Scholar", "transmutation_table", "exchange/burn",
                "Make a positive paid burn in your own Table or Tablet.", "Earn %d ordinary XP on an eligible distinct paid input", 1, 2, 3),
        DIVINING("deep_divining", "Deep Divining", "divining_rod_3", "survey/scan",
                "Read a genuine result from a Divining Rod.", "Survey %d additional blocks along the selected face", 2, 4, 6),
        KLEIN("klein_calibration", "Klein Calibration", "klein_star_ein", "relay/charge_klein",
                "Charge a Klein Star in a Relay you placed.", "Raise the Relay's Klein Star charging limit by %d%%", 20, 40, 60),
        HEAT("refined_heat", "Refined Heat", "dm_furnace", "furnace/smelt",
                "Complete a smelting cycle in a Matter Furnace you placed.", "Get %d%% more burning time per solid fuel", 20, 40, 60),
        STEP("stepped_condensation", "Stepped Condensation", "condenser_mk1", "condenser/output",
                "Accept a real paid target in an Energy Condenser you placed.", "MK1 can run two extra paid cycles per %d useful cycles", 4, 3, 2),
        REPAIR("careful_repair", "Careful Repair", "repair_talisman", "repair/action",
                "Receive a real personal repair from a Repair Talisman.", "Restore %d additional durability to each eligible repaired stack", 1, 2, 3);

        private final Id id;
        private final String name;
        private final Id item;
        private final String proof;
        private final String description;
        private final String lore;
        private final int[] benefits;

        Perk(String path, String name, String item, String proof, String description, String lore, int... benefits) {
            id = Id.of("auram", "equivalence/" + path);
            this.name = name;
            this.item = Id.of(EquivalenceProgress.MOD, item);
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
            registrar.adaptation(SKILL, perk.id, () -> new EquivalencePerk(perk));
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
        return EquivalenceProgress.has(player, perk.proof);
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

    private static final class EquivalencePerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private EquivalencePerk(Perk perk) {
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
