package art.arcane.auramtechprogression.compat.storagous;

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

public final class StoragousAdaptations {
    private static final Id SKILL = Id.parse(StoragousProgress.SKILL.toString());

    private StoragousAdaptations() {}

    public enum Perk {
        BUS("bus_calibration", "Bus Calibration", "importer", "bus/transfer",
                "Complete a real transfer using a Refined Storage bus you placed.", "Standard Importer and Exporter intervals are %d%% shorter", 30, 50, 80),
        DISK("disk_service", "Disk Service", "disk_manipulator", "disk/service",
                "Move items or fluids through a Disk Manipulator you placed.", "Disk Manipulator intervals are %d%% shorter", 30, 50, 80),
        CRAFTER("crafter_timing", "Crafter Timing", "crafter", "craft/execute",
                "Run a successful autocrafting step in a Refined Storage Crafter you placed.", "Standard Crafter intervals are %d%% shorter", 30, 50, 80),
        RANGE("signal_tuning", "Signal Tuning", "wireless_transmitter", "wireless/open",
                "Open a powered and authorized Refined Storage wireless tool.", "The permitted wireless transmitter radius is %d%% larger", 40, 70, 100),
        BATTERY("wireless_efficiency", "Wireless Efficiency", "wireless_grid", "wireless/paid",
                "Complete a wireless action that consumed charge.", "Refined Storage wireless actions use %d%% less FE", 20, 36, 52);

        private final Id id;
        private final String name;
        private final Id item;
        private final String proof;
        private final String description;
        private final String lore;
        private final int[] benefits;

        Perk(String path, String name, String item, String proof, String description, String lore, int... benefits) {
            id = Id.of("auram", "storagous/" + path);
            this.name = name;
            this.item = Id.of("refinedstorage", item);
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
            registrar.adaptation(SKILL, perk.id, () -> new StoragousPerk(perk));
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
        return StoragousProgress.has(player, perk.proof);
    }

    public static int shorter(int ticks, int percent) {
        return ticks > 0 && percent > 0 ? Math.max(1, (int) ((ticks * (100L - percent) + 99) / 100)) : ticks;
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

    private static final class StoragousPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private StoragousPerk(Perk perk) {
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
