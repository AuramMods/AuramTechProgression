package art.arcane.auramtechprogression.compat.pneumatics;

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

public final class PneumaticsAdaptations {
    private static final Id SKILL = Id.parse(PneumaticsProgress.SKILL.toString());

    private PneumaticsAdaptations() {}

    public enum Perk {
        PUMP("pump_technique", "Pump Technique", "manual_compressor", "air/manual_cycle",
                "Produce air from your own full Manual Compressor cycle.", "%d%% of the usual exhaustion per pump stroke", 80, 60, 40),
        UV("photolithography", "Photolithography", "uv_light_box", "circuit/exposed",
                "Personally prepare or collect an exposed board at a UV Light Box.", "%d%% of each exposure interval on personally loaded boards", 80, 64, 50),
        COUPLER("charge_coupler", "Charge Coupler", "charging_station", "air/charged_item",
                "Personally load and charge a tool at a Charging Station.", "%d%% of the normal transfer limit for personally slotted tools", 124, 150, 180),
        DRILL("efficient_drill", "Efficient Drill", "jackhammer", "tools/drilled",
                "Complete a paid native Jackhammer block break.", "%d%% of native air expenditure per completed Jackhammer action", 84, 68, 50),
        BOOTS("boot_regulation", "Boot Regulation", "pneumatic_boots", "armor/lift",
                "Start paid flight using a charged Jet Boots Upgrade.", "%d%% of the native lift air drain", 80, 64, 50),
        DRONE("propeller_trim", "Propeller Trim", "drone", "drone/export",
                "Transfer items into a destination with a charged Drone that you own.", "Waive two of every %d one-mL acceleration fees", 10, 5, 4);

        private final Id id;
        private final String name;
        private final Id item;
        private final String proof;
        private final String description;
        private final String lore;
        private final int[] benefits;

        Perk(String path, String name, String item, String proof, String description, String lore, int... benefits) {
            id = Id.of("auram", "pneumatics/" + path);
            this.name = name;
            this.item = Id.of("pneumaticcraft", item);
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
            registrar.adaptation(SKILL, perk.id, () -> new PneumaticsPerk(perk));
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
        return PneumaticsProgress.qualifies(player, perk.proof);
    }

    public static int scale(int value, int percent) {
        if (value <= 0 || percent <= 0) return value;
        return (int) Math.min(Integer.MAX_VALUE, (value * (long) percent + 99) / 100);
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

    private static final class PneumaticsPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private PneumaticsPerk(Perk perk) {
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
