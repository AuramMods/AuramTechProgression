package art.arcane.auramtechprogression.compat.satiscraftory;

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

public final class OptimizationMilestoneTask extends AbstractBooleanTask {
    private static TaskType type;
    private String milestone = "discovery";

    private OptimizationMilestoneTask(long id, Quest quest) {
        super(id, quest);
    }

    public static void register() {
        var id = ResourceLocation.fromNamespaceAndPath("auram", "optimization_milestone");
        type = TaskTypes.register(id, OptimizationMilestoneTask::new, () -> ItemIcon.getItemIcon(BuiltInRegistries.ITEM.get(OptimizationProgress.ICON)));
    }

    @Override
    public TaskType getType() {
        return type;
    }

    @Override
    public Component getAltTitle() {
        if (milestone.startsWith("gear/")) {
            var id = OptimizationProgress.id(milestone.substring(5));
            var item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
            if (item != Items.AIR) return Component.translatable("auram.quest.optimization.gear", item.getDescription());
        }
        return Component.translatable("discovery".equals(milestone)
                ? "auram.quest.optimization.discovery" : "auram.quest.optimization.milestone");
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
        return OptimizationProgress.has(player, "discovery") && data.canStartTasks(getQuest())
                && OptimizationProgress.qualifies(player, milestone);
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
