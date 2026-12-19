package art.arcane.auramtechprogression.compat.thermal;

import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftblibrary.icon.ItemIcon;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.AbstractBooleanTask;
import dev.ftb.mods.ftbquests.quest.task.TaskType;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Items;

public final class ThermodynamicsMilestoneTask extends AbstractBooleanTask {
    private static TaskType type;
    private String milestone = "discovery";

    private ThermodynamicsMilestoneTask(long id, Quest quest) {
        super(id, quest);
    }

    public static void register() {
        var id = ResourceLocation.fromNamespaceAndPath("auram", "thermodynamics_milestone");
        type = TaskTypes.register(id, ThermodynamicsMilestoneTask::new, () -> ItemIcon.getItemIcon(BuiltInRegistries.ITEM.get(ThermodynamicsProgress.ICON)));
    }

    @Override
    public TaskType getType() {
        return type;
    }

    @Override
    public Component getAltTitle() {
        String[] parts = milestone.split("/", 2);
        if (parts.length == 2) {
            var itemId = ThermodynamicsProgress.id(parts[1]);
            var item = itemId == null ? Items.AIR : BuiltInRegistries.ITEM.get(itemId);
            if (item != Items.AIR) {
                String detail = switch (parts[0]) {
                    case "gear", "batch", "generation", "integration", "placed" -> parts[0];
                    default -> null;
                };
                if (detail != null)
                    return Component.translatable("auram.quest.thermodynamics." + detail, item.getDescription());
            }
        }
        String detail = switch (milestone) {
            case "discovery" -> "discovery";
            case "ore/any" -> "ore";
            case "device/tree_extraction" -> "extraction";
            case "energy/fluxduct" -> "duct";
            case "generation/any" -> "dynamo";
            case "fluid/servo" -> "servo";
            case "fluid/turbo" -> "turbo";
            case "water/crops" -> "watering";
            case "harvest/any" -> "harvest";
            case "tool/mined" -> "mining";
            case "cart/travel" -> "travel";
            default -> "milestone";
        };
        return Component.translatable("auram.quest.thermodynamics." + detail);
    }

    @Override
    public int autoSubmitOnPlayerTick() {
        return 40;
    }

    @Override
    public boolean checkOnLogin() {
        return true;
    }

    @Override
    public boolean canSubmit(TeamData data, ServerPlayer player) {
        return ThermodynamicsProgress.has(player, "discovery") && data.canStartTasks(getQuest())
                && ThermodynamicsProgress.qualifies(player, milestone);
    }

    @Override
    public void writeData(CompoundTag tag) {
        super.writeData(tag);
        tag.putString("milestone", milestone);
    }

    @Override
    public void readData(CompoundTag tag) {
        super.readData(tag);
        milestone = tag.getString("milestone");
    }

    @Override
    public void writeNetData(FriendlyByteBuf buf) {
        super.writeNetData(buf);
        buf.writeUtf(milestone);
    }

    @Override
    public void readNetData(FriendlyByteBuf buf) {
        super.readNetData(buf);
        milestone = buf.readUtf();
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void fillConfigGroup(ConfigGroup config) {
        super.fillConfigGroup(config);
        config.addString("milestone", milestone, value -> milestone = value, "discovery");
    }
}
