package art.arcane.auramtechprogression.mixin.pneumatics;

import art.arcane.auram.compat.adapt.GameplaySkillXp;
import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import me.desht.pneumaticcraft.common.block.entity.ProgrammerBlockEntity;
import me.desht.pneumaticcraft.common.drone.progwidgets.ProgWidgetStart;
import me.desht.pneumaticcraft.common.drone.progwidgets.WidgetSerializer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = ProgrammerBlockEntity.class, remap = false)
abstract class ProgrammerUploadMixin {
    @WrapMethod(method = "tryProgramDrone")
    private void auram$written(Player actor, Operation<Void> original) {
        if (!(actor instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) {
            original.call(actor);
            return;
        }
        var editor = (ProgrammerBlockEntity) (Object) this;
        var before = editor.getItemInProgrammingSlot().copy();
        original.call(actor);
        var after = editor.getItemInProgrammingSlot();
        if (!after.hasTag() || ItemStack.matches(before, after)) return;
        var widgets = WidgetSerializer.getWidgetsFromNBT(after.getTag());
        if (widgets.size() > 1 && widgets.stream().anyMatch(ProgWidgetStart.class::isInstance)) {
            PneumaticsProgress.work(player, "drone/programmed", 15, "programming", 2, 20);
        }
    }
}
