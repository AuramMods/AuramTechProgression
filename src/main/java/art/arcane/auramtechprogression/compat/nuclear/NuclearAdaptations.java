package art.arcane.auramtechprogression.compat.nuclear;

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
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.UUID;

public final class NuclearAdaptations {
    private static final Id SKILL = Id.parse(NuclearProgress.SKILL.toString());

    private static final UUID WASTELAND_SPEED = UUID.fromString("d386a2c2-a53a-45d0-8ba0-368ddc53ce99");

    private NuclearAdaptations() {}

    public enum Perk {
        PROCESSOR("processor_calibration", "Processor Calibration", "manufactory", "shop/process",
                "Complete a powered processor batch with a locally loaded input.", "%d%% of stock FE for your locally loaded processor batches", 88, 74, 60),
        FURNACE("sustained_heat", "Sustained Heat", "nuclear_furnace", "shop/furnace",
                "Complete or collect a genuine Nuclear Furnace smelt.", "%d%% of the usual burn duration on personally loaded fuel", 120, 140, 164),
        SHIELD("shield_fit", "Shield Fit", "chest_hazmat", "field/shield",
                "Equip effective protection after taking a Geiger reading.", "%d%% of positive equipped radiation resistance", 116, 132, 150),
        MEDICINE("field_medicine", "Field Medicine", "radaway", "field/treat",
                "Use RadAway while carrying a measurable dose.", "%d%% of the native dose removal rate from RadAway", 120, 150, 190),
        SCRUBBER("filter_tuning", "Filter Tuning", "radiation_scrubber", "field/scrub",
                "Complete a paid Radiation Scrubber batch using your own media.", "%d%% of the usual FE for your Scrubber batch", 90, 80, 70),
        STRIDE("wasteland_surefoot", "Wasteland Surefoot", "wasteland_earth", "field/wasteland",
                "Enter NuclearCraft's Wasteland.", "+%d%% movement speed in the Wasteland", 8, 16, 24);

        private final Id id;
        private final String name;
        private final Id item;
        private final String proof;
        private final String description;
        private final String lore;
        private final int[] benefits;

        Perk(String path, String name, String item, String proof, String description, String lore, int... benefits) {
            id = Id.of("auram", "nuclear/" + path);
            this.name = name;
            this.item = Id.of("nuclearcraft", item);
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
            registrar.adaptation(SKILL, perk.id, () -> new NuclearPerk(perk));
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
        return NuclearProgress.qualifies(player, perk.proof);
    }

    static void updateStride(ServerPlayer player) {
        var movement = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (movement == null) return;
        int rankBonus = player.level().dimension() == NuclearProgress.WASTELAND ? benefit(player, Perk.STRIDE) : 0;
        double amount = rankBonus / 100.0;
        var active = movement.getModifier(WASTELAND_SPEED);
        if (active != null && active.getAmount() == amount) return;
        if (active != null) movement.removeModifier(WASTELAND_SPEED);
        if (rankBonus > 0) {
            movement.addTransientModifier(new AttributeModifier(WASTELAND_SPEED, "Nuclear Wasteland Surefoot", amount,
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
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

    private static final class NuclearPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private NuclearPerk(Perk perk) {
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
