package art.arcane.auramtechprogression.compat.thermal;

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
import net.minecraftforge.fml.ModList;

public final class ThermodynamicsAdaptations {
    private static final Id SKILL = Id.parse(ThermodynamicsProgress.SKILL.toString());

    private ThermodynamicsAdaptations() {}

    public enum Perk {
        PROCESS("calibrated_process", "Calibrated Process", "machine_frame", "batch/any", null,
                "Finish a paid Thermal machine batch you operate.",
                "Use %d%% less energy on positive-cost Thermal machine batches", 10, 20, 30),
        HEAT("heat_recovery", "Heat Recovery", "dynamo_stirling", "generation/any", "thermal_expansion",
                "Generate power with a Thermal Dynamo you operate.",
                "Recover %d%% more energy from each accepted Dynamo fuel charge", 10, 20, 30),
        DRIVE("lean_drive", "Lean Drive", "flux_drill", "tool/mined", "thermal_innovation",
                "Spend RF mining an appropriate block with an Innovation tool.",
                "Spend %d%% less RF when mining with the Fluxbore or Fluxsaw", 10, 20, 30),
        WATER("water_steward", "Water Steward", "watering_can", "water/crops", "thermal_cultivation",
                "Water a plot containing a Thermal crop.",
                "Use %d%% less water on Thermal crops", 20, 40, 60),
        PUMP("pump_tuning", "Pump Tuning", "servo_attachment", "fluid/any", "thermal_dynamics",
                "Transfer fluid through a Servo or Turbo Servo on your Fluiduct.",
                "Raise the working Servo's transfer budget by %d%%", 16, 32, 48),
        AIR("submerged_reserve", "Submerged Reserve", "underwater_minecart", "cart/air", "thermal_locomotion",
                "Receive a breath while riding a submerged Underwater Minecart.",
                "Save %d%% of the cart's otherwise consumed air", 20, 40, 60);

        private final Id id;
        private final String name;
        private final Id item;
        private final String proof;
        private final String module;
        private final String description;
        private final String lore;
        private final int[] benefits;

        Perk(String path, String name, String item, String proof, String module, String description, String lore, int... benefits) {
            id = Id.of("auram", "thermodynamics/" + path);
            this.name = name;
            this.item = Id.parse(ThermodynamicsProgress.id(item).toString());
            this.proof = proof;
            this.module = module;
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
            if (perk.module != null && !ModList.get().isLoaded(perk.module)) continue;
            String key = "adaptation." + perk.id.path().replace('/', '.');
            messages.message(key + ".name", perk.name);
            messages.message(key + ".description", perk.description);
            registrar.adaptation(SKILL, perk.id, () -> new ThermodynamicsPerk(perk));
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
        return ThermodynamicsProgress.has(player, perk.proof);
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

    private static final class ThermodynamicsPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private ThermodynamicsPerk(Perk perk) {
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
