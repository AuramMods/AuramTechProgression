package art.arcane.auramtechprogression.compat.networking;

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

public final class NetworkingAdaptations {
    private static final Id SKILL = Id.parse(NetworkingProgress.SKILL.toString());

    private NetworkingAdaptations() {}

    public enum Perk {
        CHARGE("charge_control", "Charge Control", "charger", "charger/work",
                "Pay for a charge or complete a conversion through a Charger you placed.", "Owned Chargers charge tools %d%% faster", 30, 60, 100),
        INSCRIBE("inscriber_efficiency", "Inscriber Efficiency", "inscriber", "inscriber/work",
                "Complete a real recipe in an Inscriber you placed.", "Owned Inscribers use %d%% less AE per step", 20, 40, 60),
        BUS("bus_scheduling", "Bus Scheduling", "import_bus", "bus/transfer",
                "Move real stock through an ME Bus you placed.", "Owned ME Buses can run %d additional operations per work cycle", 1, 2, 3),
        MIGRATE("cell_migration", "Cell Migration", "io_port", "cell/migrate",
                "Move stock between an ME cell and a grid using an IO Port you placed.", "Owned IO Ports have a %d%% larger stock transfer budget", 30, 60, 100),
        ASSEMBLE("assembler_tuning", "Assembler Tuning", "molecular_assembler", "assembler/work",
                "Produce an actual output on a Molecular Assembler you placed.", "Owned Molecular Assemblers can run %d%% more powered work per cycle", 40, 70, 100),
        REACH("signal_reach", "Signal Reach", "wireless_access_point", "wireless/open",
                "Open an active linked Wireless Terminal within range.", "Linked wireless points have %d%% more range for your terminal", 40, 70, 100);

        private final Id id;
        private final String name;
        private final Id item;
        private final String proof;
        private final String description;
        private final String lore;
        private final int[] benefits;

        Perk(String path, String name, String item, String proof, String description, String lore, int... benefits) {
            id = Id.of("auram", "networking/" + path);
            this.name = name;
            this.item = Id.of("ae2", item);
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
            registrar.adaptation(SKILL, perk.id, () -> new NetworkingPerk(perk));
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
        return NetworkingProgress.has(player, perk.proof);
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

    private static final class NetworkingPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private NetworkingPerk(Perk perk) {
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
