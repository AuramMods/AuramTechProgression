package art.arcane.auramtechprogression.compat.integrator;

import art.arcane.auram.compat.adapt.GameplaySkillXp;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.ModList;
import org.cyclops.integrateddynamics.RegistryEntries;
import org.cyclops.integrateddynamics.api.item.IAspectVariableFacade;
import org.cyclops.integrateddynamics.api.item.IOperatorVariableFacade;
import org.cyclops.integrateddynamics.api.item.IValueTypeVariableFacade;
import org.cyclops.integrateddynamics.api.network.IEnergyNetwork;
import org.cyclops.integrateddynamics.api.evaluate.variable.ValueDeseralizationContext;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueObjectTypeRecipe;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypes;
import org.cyclops.integrateddynamics.core.helper.NetworkHelpers;
import org.cyclops.integrateddynamics.core.helper.PartHelpers;

public final class IntegratorNetwork {
    private IntegratorNetwork() {}

    static void opened(PlayerContainerEvent.Open event) {
        if (event.getEntity() instanceof ServerPlayer player && GameplaySkillXp.eligible(player)
                && ModList.get().isLoaded("integratedterminals")) {
            IntegratorTerminals.opened(player, event.getContainer());
        }
    }

    static void advanced(AdvancementEvent.AdvancementEarnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        String proof = switch (event.getAdvancement().getId().toString()) {
            case "integrateddynamics:aspects/redstone_observement" -> "part/display";
            case "integrateddynamics:aspects/redstone_transmission" -> "part/transmission";
            case "integrateddynamics:advanced_network_components/variable_materialization" -> "logic/materializer";
            case "integrateddynamics:advanced_network_components/variable_proxying" -> "logic/proxy";
            case "integrateddynamics:nbt/lectern_data" -> "logic/nbt";
            default -> null;
        };
        if (proof != null) IntegratorProgress.work(player, proof, 15, "circuit", 0, 0);
    }

    public static void card(Player actor, ItemStack before, ItemStack output) {
        if (!(actor instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)
                || output.getItem() != RegistryEntries.ITEM_VARIABLE || ItemStack.matches(before, output)) return;
        var context = ValueDeseralizationContext.of(player.level());
        var facade = RegistryEntries.ITEM_VARIABLE.getVariableFacade(context, output);
        if (facade == null || !facade.isValid()) return;
        var previous = RegistryEntries.ITEM_VARIABLE.getVariableFacade(context, before);
        boolean newIdentity = previous == null || !previous.isValid() || previous.getId() != facade.getId();
        String proof;
        int xp;
        if (facade instanceof IAspectVariableFacade) {
            proof = "card/reader";
            xp = 9;
        } else if (facade instanceof IOperatorVariableFacade) {
            proof = "card/operator";
            xp = 12;
        } else if (facade instanceof IValueTypeVariableFacade<?> value) {
            var type = value.getValueType();
            if (value.getValue() instanceof ValueObjectTypeRecipe.ValueRecipe recipe && recipe.getRawValue().isEmpty()) return;
            proof = type == ValueTypes.OBJECT_RECIPE ? "card/recipe"
                    : type == ValueTypes.LIST ? "card/list" : "card/constant";
            xp = type == ValueTypes.OBJECT_RECIPE ? 15 : 8;
        } else {
            return;
        }
        IntegratorProgress.work(player, proof, xp, "programming", newIdentity ? 2 : 0, 24);
    }

    public static void placed(UseOnContext context, String itemPath) {
        if (!(context.getPlayer() instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        if (itemPath.startsWith("part_") && itemPath.endsWith("_reader")) {
            IntegratorProgress.work(player, "part/reader", 8, "parts", 0, 0);
        }
        IntegratorProgress.work(player, "installed/" + itemPath, 6, "parts", 1, 18);
    }

    static void survey(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START
                || !(event.getEntity() instanceof ServerPlayer player) || !player.isSecondaryUseActive()
                || !IntegratorProgress.itemId("wrench").equals(IntegratorProgress.itemId(event.getItemStack()))
                || !player.level().hasChunkAt(event.getPos())) return;
        int rank = IntegratorAdaptations.benefit(player, IntegratorAdaptations.Perk.SURVEY);
        if (rank == 0) return;
        var pos = event.getPos();
        var level = player.level();
        var container = PartHelpers.getPartContainer(level, pos, event.getFace()).resolve().orElse(null);
        if (container == null) return;
        event.setCanceled(true);
        if (container.getParts().isEmpty()) player.sendSystemMessage(Component.translatable("auram.integrator.survey.none"));
        container.getParts().forEach((direction, part) -> {
            var line = Component.translatable("auram.integrator.survey.part",
                    direction.getSerializedName(), Component.translatable(part.getTranslationKey()));
            var state = container.getPartState(direction);
            if (rank >= 2 && state != null) {
                line.append(Component.translatable("auram.integrator.survey.settings",
                        state.getChannel(), state.getUpdateInterval()).withStyle(ChatFormatting.GRAY));
            }
            player.sendSystemMessage(line);
        });
        if (rank >= 3) NetworkHelpers.getNetwork(level, pos, event.getFace()).ifPresent(network -> {
            int rate = NetworkHelpers.getEnergyNetwork(network).map(IEnergyNetwork::getConsumptionRate).orElse(0);
            player.sendSystemMessage(Component.translatable("auram.integrator.survey.network", network.getElements().size(), rate));
        });
    }
}
