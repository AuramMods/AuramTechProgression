package art.arcane.auramtechprogression.compat.industrialforegoing.progression;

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
import com.buuz135.industrial.item.infinity.ItemInfinity;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class IndustrialistAdaptations {
    private static final Id SKILL = Id.parse(IndustrialistProgress.SKILL.toString());

    private IndustrialistAdaptations() {}

    private enum Perk {
        RUBBER("rubber_recovery", "Rubber Recovery", "latex_processing_unit", "work/rubber",
                "Make Tiny Dry Rubber in a working Latex Processing Unit. Save latex in batches run by your machine.",
                "Save %d mB Latex per Tiny Dry Rubber", 25),
        CHAMBER("chamber_timing", "Chamber Timing", "dissolution_chamber", "work/dissolve",
                "Complete a Dissolution Chamber recipe. Your future batches take fewer ticks.",
                "%d%% fewer ticks per Dissolution batch", 10),
        BEDS("waterwise_beds", "Waterwise Beds", "hydroponic_bed", "farm/hydroponic",
                "Run a productive Hydroponic Bed. Your beds use less water or lava.",
                "Save %d mB water or lava per paid growth cycle", 1),
        LASER("laser_economy", "Laser Economy", "laser_drill", "laser/ore",
                "Produce ore with a powered Laser Drill and Ore Laser Base. Future drill pulses spend less FE.",
                "%d%% less FE spent per successful Laser Drill pulse", 10),
        BIOFUEL("diverse_brew", "Diverse Brew", "bioreactor", "power/diverse",
                "Make Biofuel with at least three distinct ingredients. Get more Biofuel from diverse recipes.",
                "%d%% extra Biofuel from batches with three or more inputs", 10),
        FREIGHT("freight_batching", "Freight Batching", "item_transporter_type", "transport/items",
                "Deliver items through a configured Item Transporter. It can send a larger batch per pull.",
                "Up to %d more items per Item Transporter pull", 1),
        CHARGE("charge_recovery", "Charge Recovery", "infinity_drill", "tools/mining",
                "Pay to break a block with an Infinity Drill or Saw. Recover some of their future FE or Biofuel charges.",
                "Recover %d%% FE or %d mB Biofuel, leaving at least one unit spent", 10);

        final Id id;
        final String name;
        final Id icon;
        final String proof;
        final String description;
        final String rankText;
        final int amount;

        Perk(String path, String name, String icon, String proof, String description, String rankText, int amount) {
            this.id = Id.of("auram", "industrialist/" + path);
            this.name = name;
            this.icon = Id.of("industrialforegoing", icon);
            this.proof = proof;
            this.description = description;
            this.rankText = rankText;
            this.amount = amount;
        }
    }

    static void register(ContentRegistrar registrar) {
        var messages = MessageBundle.builder();
        for (Perk perk : Perk.values()) {
            String key = "adaptation." + perk.id.path().replace('/', '.');
            messages.message(key + ".name", perk.name);
            messages.message(key + ".description", perk.description);
            registrar.adaptation(SKILL, perk.id, () -> new IndustrialPerk(perk));
        }
        registrar.messages(messages.build());
        registrar.listener(new Unlocks());
    }

    private static int rank(ServerPlayer player, Perk perk) {
        if (player == null || !GameplaySkillXp.eligible(player) || !IndustrialistProgress.has(player, perk.proof)) return 0;
        var profile = AuramAdapt.profile(player);
        if (profile == null || !AuramSkills.permits(profile, SKILL)) return 0;
        return AdaptApi.content().adaptation(perk.id)
                .map(adaptation -> Math.min(3, adaptation.getActiveLevel(profile.player()))).orElse(0);
    }

    private static int benefit(BlockEntity tile, Perk perk) {
        return rank(IndustrialistProgress.owner(tile), perk) * perk.amount;
    }

    public static int latexCharge(BlockEntity tile, int original) {
        return Math.max(1, original - benefit(tile, Perk.RUBBER));
    }

    public static int chamberTicks(BlockEntity tile, int original) {
        if (original <= 1) return original;
        return Math.max(1, original - (int) ((long) original * benefit(tile, Perk.CHAMBER) / 100));
    }

    public static int irrigation(BlockEntity tile, int original) {
        return original == 10 ? original - benefit(tile, Perk.BEDS) : original;
    }

    public static int laserCost(BlockEntity tile, int original) {
        if (original <= 0) return original;
        return Math.max(1, original - (int) ((long) original * benefit(tile, Perk.LASER) / 100));
    }

    public static int biofuel(BlockEntity tile, int original, int space) {
        int bonus = (int) ((long) original * benefit(tile, Perk.BIOFUEL) / 100);
        return original + Math.min(Math.max(0, space - original), bonus);
    }

    public static float freight(BlockEntity tile, float original) {
        return original + benefit(tile, Perk.FREIGHT);
    }

    public static void recoverCharge(ServerPlayer player, ItemInfinity tool, ItemStack stack, long beforeEnergy, int beforeFuel) {
        int rank = rank(player, Perk.CHARGE);
        if (rank <= 0) return;
        int consumedFuel = beforeFuel - tool.getFuelFromStack(stack);
        if (consumedFuel > 1) {
            var fluid = stack.getOrCreateTag().getCompound("Fluid");
            fluid.putInt("Amount", tool.getFuelFromStack(stack) + Math.min(rank, consumedFuel - 1));
        }
        long energy = ItemInfinity.getPowerFromStack(stack);
        long spent = beforeEnergy - energy;
        if (spent > 1) {
            long refund = Math.min(spent - 1, (long) (spent * rank * Perk.CHARGE.amount / 100D));
            stack.getOrCreateTag().putLong("Energy", energy + refund);
        }
    }

    public static final class Unlocks {
        @Handle
        public void beforeLearn(AdaptationLearnEvent event) {
            if (!SKILL.equals(event.skill()) || event.forced() || !(event.player() instanceof ModPlayerRef reference)) return;
            for (Perk perk : Perk.values()) {
                if (perk.id.equals(event.adaptation()) && !IndustrialistProgress.has(reference.handle(), perk.proof)) {
                    event.setCancelled(true);
                    reference.handle().displayClientMessage(Component.literal(perk.description), true);
                    return;
                }
            }
        }
    }

    private static final class IndustrialPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private IndustrialPerk(Perk perk) {
            super(perk.id);
            this.perk = perk;
            registerConfiguration(RankedConfig.class);
            setIcon(Icon.item(perk.icon).sprite(Id.of("auram", "gui/adaptation/" + perk.id.path())));
        }

        @Override
        public void addStats(int level, StatLines lines) {
            int rank = Math.max(1, Math.min(level, 3));
            lines.addLore(perk.rankText.formatted(rank * perk.amount, rank));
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
