package art.arcane.auramtechprogression.compat.quantum;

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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class QuantumAdaptations {
    private static final Id SKILL = Id.parse(QuantumProgress.SKILL.toString());

    private QuantumAdaptations() {}

    public enum Perk {
        MINE("luminous_prospecting", "Luminous Prospecting", "quantum_ore", "mine/luminous",
                "Mine Quantum Ore with a tool that releases experience.", "Quantum Ore drops %d more ordinary Minecraft experience", 1, 2, 3),
        IMPRINT("imprint_recovery", "Imprint Recovery", "observation_essence", "imprint",
                "Craft a programmed observer-dependent or quantum block.", "Recover an essence on %d%% of completed face imprints", 30, 60, 90),
        PAIR("resonant_pairing", "Resonant Pairing", "entanglement_essence", "pair",
                "Craft a matched pair of qBlocks or Quantum Computers.", "Recover the essence on %d%% of completed pairs", 20, 40, 60),
        ICE("ice_salvage", "Ice Salvage", "coolant_cell", "coolant/refill",
                "Refill a worn Coolant Cell with Blue Ice.", "Recover Blue Ice on %d%% of completed refills", 20, 40, 60),
        COOLANT("cryogenic_recovery", "Cryogenic Recovery", "quantum_computer", "swap/cargo",
                "Energize stations and exchange actual cargo blocks.", "Preserve a charge on %d%% of completed cargo swaps", 20, 40, 60);

        private final Id id;
        private final String name;
        private final Id item;
        private final String proof;
        private final String description;
        private final String lore;
        private final int[] benefits;

        Perk(String path, String name, String item, String proof, String description, String lore, int... benefits) {
            id = Id.of("auram", "quantum/" + path);
            this.name = name;
            this.item = Id.of(QuantumProgress.MOD, item);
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
            registrar.adaptation(SKILL, perk.id, () -> new QuantumPerk(perk));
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

    public static boolean retainCharge(ServerPlayer player) {
        return recovered(player, Perk.COOLANT);
    }

    static void refund(ServerPlayer player, Perk perk, Item item) {
        if (!recovered(player, perk)) return;
        var refund = new ItemStack(item);
        if (!player.getInventory().add(refund)) player.drop(refund, false);
    }

    private static boolean recovered(ServerPlayer player, Perk perk) {
        return QuantumProgress.recoverResource(player, perk.id.path(), benefit(player, perk));
    }

    private static boolean available(ServerPlayer player, Perk perk) {
        return switch (perk) {
            case IMPRINT -> QuantumProgress.has(player, "imprint/observer_dependent_block")
                    || QuantumProgress.has(player, "imprint/quantum_block");
            case PAIR -> QuantumProgress.has(player, "pair/qblock") || QuantumProgress.has(player, "pair/computer");
            default -> QuantumProgress.has(player, perk.proof);
        };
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

    private static final class QuantumPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private QuantumPerk(Perk perk) {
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
