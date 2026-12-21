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
import art.arcane.adapt.platform.value.Loc;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import art.arcane.auram.compat.adapt.LegacyUnlocks;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;

public final class StoragousAdaptations {
    private static final Id SKILL = Id.parse(StoragousProgress.SKILL.toString());

    private StoragousAdaptations() {}

    public enum Perk {
        BUS("bus_calibration", "Sorting Pouch", "importer", "bus/transfer", "Move stock through a bus you placed.",
                "Sneak-use a sample on an Importer with an Improved Processor offhand. Repeat to forget it.",
                "Fresh matching pickups go into the attached inventory when you open a Grid on that network.",
                "Link up to eight samples to different Importers.",
                "Open a charged Wireless Grid in range to dock remotely. Pay the normal insert cost per stack."),
        DISK("disk_service", "Loadout Disk", "disk_manipulator", "disk/service", "Move stock through your Disk Manipulator.",
                "Sneak-use a Grid with an Improved Processor offhand. Stand nearby.",
                "Use the top face to save your hotbar or a side face to exchange it with Grid stock.",
                "Save armor, food and charged tools too. Exact charge and wear must match.",
                "Use the bottom face to request missing supplies from the Crafter, then swap when ready."),
        CRAFTER("crafter_timing", "Rain Check", "crafter", "craft/execute", "Autocraft an item in your Crafter.",
                "Sneak-use your desired output on a Grid with a Pattern offhand. Keep the Grid within eight blocks.",
                "Keep a request for the held amount open for one minute. Repeat to check or start it. Empty hand cancels.",
                "See which parts are missing and how many to deliver.",
                "Reserve arrivals and start automatically when the final ingredient lands. One reservation per network."),
        RANGE("signal_tuning", "Signal Trail", "wireless_transmitter", "wireless/grid", "Open a Wireless Grid.",
                "With a linked Wireless Grid offhand, sneak-use a block with the listed item.",
                "Use a compass to track remaining coverage for a minute.",
                "Use a feather for the bearing to the nearest working transmitter.",
                "Use a Wireless Transmitter to preview new coverage from your feet."),
        BATTERY("wireless_efficiency", "Network Magnet", "wireless_grid", "wireless/paid", "Spend wireless charge.",
                "Sneak-use a sample on a Grid with its Wireless Grid offhand. Keep it offhand and in range. Each transfer uses normal FE.",
                "Send matching new pickups to storage. Repeat to stop or choose a different sample to replace it.",
                "Select a stack of 2 or more identical items to keep one full stack and send only the excess.",
                "When keeping a stack, automatically top up the selected food, arrows or blocks from storage.");

        final Id id;
        private final String name;
        private final Id item;
        final String proof;
        private final String description;
        private final String unlock;
        private final String[] ranks;

        Perk(String path, String name, String item, String proof, String unlock, String description, String... ranks) {
            id = Id.of("auram", "storagous/" + path);
            this.name = name;
            this.item = Id.of("refinedstorage", item);
            this.proof = proof;
            this.description = description;
            this.unlock = "Unlock: " + unlock;
            this.ranks = ranks;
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

    static int rank(ServerPlayer player, Perk perk) {
        if (!GameplaySkillXp.eligible(player) || !player.isAlive() || !player.mayBuild() || !available(player, perk)) return 0;
        var profile = AuramAdapt.profile(player);
        if (profile == null || !AuramSkills.permits(profile, SKILL)) return 0;
        int learned = profile.skill(SKILL).adaptations().getOrDefault(perk.id, 0);
        return AdaptApi.content().adaptation(perk.id)
                .map(adaptation -> Math.min(Math.min(3, learned), adaptation.getActiveLevel(profile.player()))).orElse(0);
    }

    static boolean permits(ServerPlayer player, Perk perk, int required, BlockPos pos, boolean edit) {
        if (!pos.closerToCenterThan(player.position(), edit ? 32 : 72) || !FieldKit.permitted(player, pos, edit)
                || rank(player, perk) < required) return false;
        var ref = AuramAdapt.profile(player).player();
        var target = new Loc(ref.world(), pos.getX(), pos.getY(), pos.getZ());
        return AdaptApi.content().adaptation(perk.id).map(power -> power.getActiveInteractLevel(ref, target) >= required
                && (!edit || power.getActiveBlockPlaceLevel(ref, target) >= required
                && power.getActiveBlockBreakLevel(ref, target) >= required)).orElse(false);
    }

    private static boolean available(ServerPlayer player, Perk perk) {
        return LegacyUnlocks.eligible(player, perk.id, StoragousProgress.has(player, perk.proof));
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
                    reference.handle().displayClientMessage(Component.literal(perk.unlock), true);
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
            lines.addLore(perk.unlock);
            for (int index = 0; index < Math.max(1, Math.min(3, level)); index++) {
                lines.addLore("I".repeat(index + 1) + ": " + perk.ranks[index]);
            }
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
