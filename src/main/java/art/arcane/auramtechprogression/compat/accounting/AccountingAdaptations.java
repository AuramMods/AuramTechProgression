package art.arcane.auramtechprogression.compat.accounting;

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
import com.tom.storagemod.tile.InventoryConnectorBlockEntity;
import com.tom.storagemod.util.InfoHandler;
import com.tom.storagemod.util.MultiItemHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class AccountingAdaptations {
    private static final Id SKILL = Id.parse(AccountingProgress.SKILL.toString());
    private static final String LAST_POSTING = "auramAccountingPostingTick";

    private AccountingAdaptations() {}

    private enum Perk {
        POSTING("posting_slip", "Posting Slip", "storage_terminal", "desk/deposit",
                "Make a successful terminal deposit. Your terminal confirms the exact quantity moved and its item name.",
                "Show postings of 16+ items", "Show postings of 8+ items", "Show postings of any size"),
        SURVEY("network_survey", "Network Survey", "inventory_connector", "network/audit",
                "Read an active Inventory Connector. Subsequent audits show more detail about the connected storage.",
                "Show the occupied-slot percentage", "Also show live inventory endpoints", "Also show the largest endpoint’s slot count"),
        DISPATCH("scheduled_dispatch", "Scheduled Dispatch", "inventory_hopper_basic", "routing/dispatch",
                "Operate a Basic Inventory Hopper. Hoppers you operate can transfer their next item sooner while you are in their dimension.",
                "8-tick cooldown after a transfer", "6-tick cooldown after a transfer", "4-tick cooldown after a transfer"),
        SIGNAL("steady_signal", "Steady Signal", "level_emitter", "stock/signal",
                "Change a Level Emitter's output with real stock. Your active emitters hold their signal briefly across small differences in stock.",
                "Hold for 1 item past the threshold", "Hold for 2 items past the threshold", "Hold for 3 items past the threshold"),
        PORTABLE("portable_desk", "Portable Desk", "wireless_terminal", "remote/aimed",
                "Open a terminal with the aimed Wireless Terminal. Increase your line-of-sight reach and Advanced Wireless operating radius.",
                "+4 blocks basic, +16 blocks advanced", "+8 blocks basic, +32 blocks advanced", "+12 blocks basic, +48 blocks advanced");

        final Id id;
        final String name;
        final Id item;
        final String proof;
        final String description;
        final String[] ranks;

        Perk(String id, String name, String item, String proof, String description, String... ranks) {
            this.id = Id.of("auram", "accounting/" + id);
            this.name = name;
            this.item = Id.of("toms_storage", "ts." + item);
            this.proof = proof;
            this.description = description;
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

    private static int rank(Player user, Perk perk) {
        if (!(user instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)
                || !AccountingProgress.has(player, perk.proof)) return 0;
        var profile = AuramAdapt.profile(player);
        if (profile == null || !AuramSkills.permits(profile, SKILL)) return 0;
        return AdaptApi.content().adaptation(perk.id)
                .map(adaptation -> Math.min(3, adaptation.getActiveLevel(profile.player()))).orElse(0);
    }

    static void showPosting(ServerPlayer player, ItemStack type, int quantity, boolean deposit) {
        int rank = rank(player, Perk.POSTING);
        if (rank <= 0 || quantity < (rank == 3 ? 1 : rank == 2 ? 8 : 16)) return;
        long tick = player.level().getGameTime();
        var data = player.getPersistentData();
        if (data.contains(LAST_POSTING) && tick - data.getLong(LAST_POSTING) < 5
                && tick >= data.getLong(LAST_POSTING)) return;
        data.putLong(LAST_POSTING, tick);
        player.displayClientMessage(Component.translatable(deposit ? "auram.accounting.deposit" : "auram.accounting.withdraw",
                quantity, type.getHoverName()), true);
    }

    public static void showAudit(Player player, InventoryConnectorBlockEntity connector, int total, int free) {
        int rank = rank(player, Perk.SURVEY);
        if (rank <= 0 || total <= 0) return;
        int utilization = (int) (100L * (total - free) / total);
        Component report = Component.translatable("auram.accounting.survey.usage", utilization);
        if (rank >= 2 && connector.getInventory().orElse(null) instanceof MultiItemHandler network) {
            int endpoints = 0;
            int largest = 0;
            for (var handle : network.getHandlers()) {
                var inventory = handle.orElse(null);
                if (inventory == null || inventory instanceof InfoHandler) continue;
                int slots = inventory.getSlots();
                if (slots <= 0) continue;
                endpoints++;
                largest = Math.max(largest, slots);
            }
            report = rank == 2 ? Component.translatable("auram.accounting.survey.endpoints", utilization, endpoints)
                    : Component.translatable("auram.accounting.survey.largest", utilization, endpoints, largest);
        }
        player.displayClientMessage(report, false);
    }

    public static int dispatchCooldown(BlockEntity hopper, int nativeTicks) {
        return nativeTicks - 2 * rank(AccountingProgress.operator(hopper), Perk.DISPATCH);
    }

    public static int releaseThreshold(BlockEntity emitter, int nativeThreshold, boolean lessThan) {
        int rank = rank(AccountingProgress.operator(emitter), Perk.SIGNAL);
        long adjusted = (long) nativeThreshold + (lessThan ? rank : -rank);
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, adjusted));
    }

    public static int remoteRange(Player player, int nativeRange, boolean advanced) {
        return nativeRange + (advanced ? 8 : 4) * rank(player, Perk.PORTABLE);
    }

    public static final class Unlocks {
        @Handle
        public void beforeLearn(AdaptationLearnEvent event) {
            if (!SKILL.equals(event.skill()) || event.forced() || !(event.player() instanceof ModPlayerRef reference)) return;
            for (Perk perk : Perk.values()) {
                if (perk.id.equals(event.adaptation()) && !AccountingProgress.has(reference.handle(), perk.proof)) {
                    event.setCancelled(true);
                    reference.handle().displayClientMessage(Component.literal(perk.description), true);
                    return;
                }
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
            lines.addLore(perk.ranks[Math.max(1, Math.min(level, 3)) - 1]);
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
