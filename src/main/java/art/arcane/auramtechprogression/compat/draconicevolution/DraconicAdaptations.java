package art.arcane.auramtechprogression.compat.draconicevolution;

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
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.ModList;

public final class DraconicAdaptations {
    private static final Id SKILL = Id.parse(DraconicProgress.SKILL.toString());

    private DraconicAdaptations() {}

    public enum Perk {
        FUSION("fusion_timing", "Fusion Memory", "crafting_core", "fusion/paid", "Finish a fusion.",
                "Save two layouts per session. Light the injectors for the selected job.",
                "Tap the core with paper to save or a torch to show. Use a stick to switch.",
                "Tap with a hopper to fill from your pack by tier.",
                "Tap with a clock to queue both jobs for up to 10 minutes. Stay under 16 blocks away and take each result. Tap again to cancel.",
                "Uses your ingredients and normal fusion power. No cooldown."),
        LINK("efficient_link", "Lifeline", "item_wyvern_energy_link", "energy/link_charge", "Charge gear through an Energy Link.",
                "Beam OP to a machine for 15 seconds.",
                "Tap the machine with a linked tool. Keep holding it within 12 blocks.",
                "Hold redstone offhand to follow a nearby player who stays crouched in sight.",
                "Hold a torch offhand to charge your gear and visible crouching players' gear within six blocks of the spot.",
                "Up to 2,000 OP per tick per player or machine. Tap again to stop."),
        BOW("efficient_release", "Dragon's Eye", "wyvern_bow", "tool/bow", "Fire a modular bow.",
                "Hang a shot up to six blocks ahead. It fires at a passing monster.",
                "Sneak and shoot a modular bow with string offhand.",
                "Sneak and hit a monster with the bow to aim the shot.",
                "Sneak and shoot with a tripwire hook offhand to hang 2 to 6 shots, up to 24 blocks apart. A monster crossing the line fires them all.",
                "Normal shot cost. Shots wait 30 seconds, then fly on."),
        SHIELD("shield_recovery", "Impact Battery", "item_wyvern_shield_control", "tool/shield", "Let your shield recover after a hit.",
                "Save the last blocked hit for a blast within six blocks.",
                "Tap the ground with redstone dust.",
                "Shoot a modular bow while sneaking with dust offhand to add the hit to your shot.",
                "Tap with a redstone block for a six-block dome. Each point stops one incoming shot for up to 10 seconds.",
                "One worn or held item must supply 1,000 OP per point, up to 40 points. No cooldown."),
        PEARL("pearl_reserve", "Return Rift", "advanced_dislocator", "transport/blink", "Blink with an Advanced Dislocator.",
                "Return to your starting point within five seconds.",
                "Tap a block with the Dislocator within four blocks of where you landed.",
                "Hold a hopper offhand to fetch a dropped item at the start.",
                "Tap with a pearl offhand to extend the rift to 15 seconds. Tap again to return. A companion at your landing spot can then tap with a pearl to follow.",
                "Normal blink cost. Extending the rift spends one extra stored pearl. No cooldown.");

        private final Id id;
        private final String name;
        private final Id item;
        private final String proof;
        private final String description;
        private final String unlock;
        private final String control;
        private final String second;
        private final String third;
        private final String cost;

        Perk(String path, String name, String item, String proof, String unlock, String description, String control, String second, String third, String cost) {
            id = Id.of("auram", "draconic/" + path);
            this.name = name;
            this.item = Id.of("draconicevolution", item);
            this.proof = proof;
            this.description = description;
            this.unlock = "Unlock: " + unlock;
            this.control = control;
            this.second = second;
            this.third = third;
            this.cost = cost;
        }
    }

    static void register(ContentRegistrar registrar) {
        var messages = MessageBundle.builder();
        for (Perk perk : Perk.values()) {
            String key = "adaptation." + perk.id.path().replace('/', '.');
            messages.message(key + ".name", perk.name);
            messages.message(key + ".description", perk.description);
            registrar.adaptation(SKILL, perk.id, () -> new DraconicPerk(perk));
        }
        registrar.messages(messages.build());
        registrar.listener(new Unlocks());
    }

    public static int benefit(Player actor, Perk perk) {
        if (!(actor instanceof ServerPlayer player) || !player.isAlive()
                || !GameplaySkillXp.eligible(player) || !available(player, perk)) return 0;
        var profile = AuramAdapt.profile(player);
        if (profile == null || !AuramSkills.permits(profile, SKILL)) return 0;
        return AdaptApi.content().adaptation(perk.id).map(adaptation -> {
            int active = adaptation.getActiveLevel(profile.player());
            return Math.min(3, Math.min(active, profile.skill(SKILL).adaptations().getOrDefault(perk.id, 0)));
        }).orElse(0);
    }

    private static boolean available(ServerPlayer player, Perk perk) {
        return LegacyUnlocks.eligible(player, perk.id, DraconicProgress.has(player, perk.proof));
    }

    static boolean access(ServerPlayer player, Perk perk, BlockPos pos) {
        if (!player.blockPosition().closerThan(pos, 64)) return false;
        var adaptation = AdaptApi.content().adaptation(perk.id).orElseThrow();
        var profile = AuramAdapt.profile(player);
        if (profile == null) return false;
        var actor = profile.player();
        var level = player.serverLevel();
        boolean claims = ModList.get().isLoaded("ftbchunks");
        return level.isInWorldBounds(pos) && level.hasChunkAt(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.mayInteract(player, pos) && (!claims || Claims.allows(player, pos))
                && adaptation.canInteract(actor, new Loc(actor.world(), pos.getX(), pos.getY(), pos.getZ()));
    }

    private static final class Claims {
        static boolean allows(ServerPlayer player, BlockPos pos) {
            var api = FTBChunksAPI.api();
            return api.isManagerLoaded() && !api.getManager().shouldPreventInteraction(player, InteractionHand.MAIN_HAND,
                    pos, Protection.EDIT_BLOCK, null);
        }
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

    private static final class DraconicPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private DraconicPerk(Perk perk) {
            super(perk.id);
            this.perk = perk;
            registerConfiguration(RankedConfig.class);
            setIcon(Icon.item(perk.item).sprite(Id.of("auram", "gui/adaptation/" + perk.id.path())));
        }

        @Override
        public void addStats(int level, StatLines lines) {
            lines.addLore(perk.description);
            if (level >= 2) lines.addLore(perk.second);
            if (level >= 3) lines.addLore(perk.third);
            lines.addLore(perk.unlock);
            lines.addLore(perk == Perk.BOW ? perk.control : "Sneak and left-click. " + perk.control);
            lines.addLore(perk.cost);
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
