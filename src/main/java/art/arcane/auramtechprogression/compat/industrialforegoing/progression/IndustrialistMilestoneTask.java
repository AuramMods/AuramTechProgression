package art.arcane.auramtechprogression.compat.industrialforegoing.progression;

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

public final class IndustrialistMilestoneTask extends AbstractBooleanTask {
    private static TaskType type;
    private String milestone = "discovery";

    private IndustrialistMilestoneTask(long id, Quest quest) {
        super(id, quest);
    }

    public static void register() {
        var id = ResourceLocation.fromNamespaceAndPath("auram", "industrialist_milestone");
        type = TaskTypes.register(id, IndustrialistMilestoneTask::new, () -> ItemIcon.getItemIcon(BuiltInRegistries.ITEM.get(IndustrialistProgress.ICON)));
    }

    @Override
    public TaskType getType() {
        return type;
    }

    @Override
    public Component getAltTitle() {
        return Component.translatable("discovery".equals(milestone)
                ? "auram.quest.industrialist.discovery" : "auram.quest.industrialist.milestone");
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
        return IndustrialistProgress.has(player, "discovery") && data.canStartTasks(getQuest())
                && IndustrialistProgress.qualifies(player, milestone);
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
