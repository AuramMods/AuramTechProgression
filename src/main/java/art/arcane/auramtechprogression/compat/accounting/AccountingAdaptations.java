package art.arcane.auramtechprogression.compat.accounting;

import art.arcane.auramtechprogression.compat.field.FieldActions;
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

public final class AccountingAdaptations {
    private static final Id SKILL = Id.parse(AccountingProgress.SKILL.toString());

    private AccountingAdaptations() {}

    public enum Perk {
        POST("posting_slip", "Posting Slip", "storage_terminal", "desk/deposit", "Deposit through a terminal.",
                "Trace your last terminal deposit to physical storage.",
                "See the item and amount. Only fully traced deposits give a receipt with chest coordinates.",
                "With a receipt, press Adapt with paper at the terminal to undo your last unchanged deposit.",
                "Press Adapt with paper at another chest to reroute that deposit instead. Stay in reach of the terminal."),
        SURVEY("network_survey", "Network Survey", "inventory_connector", "network/audit", "Read a connected Inventory Connector.",
                "Press Adapt with a sample at the connector.",
                "Light up matching chests and count free slots.",
                "Find supplies behind filters or disconnected cable ends within 16 blocks.",
                "Press Adapt with a compass at a connected chest. Sneak + Adapt with the sample at the connector. Restore the route within 1 minute to move up to one stack."),
        CLERK("scheduled_dispatch", "Stock Clerk", "inventory_hopper_basic", "routing/dispatch", "Move an item through your Basic Inventory Hopper.",
                "Set a hopper filter. Hold paper offhand. Press Adapt with a sample to list its count. Reapply the filter to resume normal transfers.",
                "Press Adapt empty-handed with paper offhand to pack the list for one crate, then stop.",
                "Sneak when starting to count supplies already in the crate.",
                "Point the hopper into a Create Portable Storage Interface to pack the next docked contraption."),
        SIGNAL("steady_signal", "Steady Signal", "level_emitter", "stock/signal", "Trigger your Level Emitter.",
                "Set the low count in the emitter. Press Adapt with a larger stack of its item to set the high count.",
                "Switch at the low and high counts instead of chattering in between.",
                "Ignore a shortage for three seconds after a cart leaves.",
                "Mark your hopper with a compass, then sneak while setting the high count. Refill to that count whenever stock runs low."),
        WATCH("portable_desk", "Stock Watch", "wireless_terminal", "remote/any", "Open a terminal with a wireless device.",
                "Hold that wireless device. Stay in range. Keep a basic device aimed at the terminal.",
                "Press Adapt with a sample offhand to pin its count. LOW means below sample size. Pin up to 6. Sneak + Adapt with the sample to unpin.",
                "Empty your offhand and press Adapt to pull up to one stack of the last pin.",
                "Press Adapt with a compass at your filtered hopper. Hold the device again and sneak + Adapt with an empty offhand to top up the crate.");

        final Id id;
        private final String name;
        private final Id item;
        final String proof;
        private final String description;
        private final String unlock;
        private final String[] ranks;

        Perk(String path, String name, String item, String proof, String unlock, String description, String... ranks) {
            id = Id.of("auram", "accounting/" + path);
            this.name = name;
            this.item = Id.of("toms_storage", "ts." + item);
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
            registrar.adaptation(SKILL, perk.id, () -> new AccountingPerk(perk));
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
        if (!pos.closerToCenterThan(player.position(), 72) || !FieldActions.permitted(player, pos, edit)
                || rank(player, perk) < required) return false;
        var ref = AuramAdapt.profile(player).player();
        var target = new Loc(ref.world(), pos.getX(), pos.getY(), pos.getZ());
        return AdaptApi.content().adaptation(perk.id).map(power -> power.getActiveInteractLevel(ref, target) >= required
                && (!edit || power.getActiveBlockPlaceLevel(ref, target) >= required
                && power.getActiveBlockBreakLevel(ref, target) >= required)).orElse(false);
    }

    private static boolean available(ServerPlayer player, Perk perk) {
        return LegacyUnlocks.eligible(player, perk.id, AccountingProgress.has(player, perk.proof));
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

    private static final class AccountingPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private AccountingPerk(Perk perk) {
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
