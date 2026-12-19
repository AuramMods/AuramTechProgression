package art.arcane.auramtechprogression.mixin;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

import java.io.IOException;
import java.util.List;
import java.util.Set;

public final class TechProgressionMixinPlugin implements IMixinConfigPlugin {
    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        String group = mixinClassName.substring("art.arcane.auramtechprogression.mixin.".length(), mixinClassName.lastIndexOf('.'));
        String anchor = switch (group) {
            case "create.progression" -> "com.simibubi.create.Create";
            case "draconicevolution" -> "com.brandon3055.draconicevolution.DraconicEvolution";
            case "enderio.progression" -> "com.enderio.enderio.foundation.block.entity.MachineBlockEntity";
            case "engineer" -> targetClassName;
            case "extremism" -> "it.zerono.mods.extremereactors.ExtremeReactors";
            case "industrialforegoing.progression" -> "com.buuz135.industrial.IndustrialForegoing";
            case "integrator" -> "org.cyclops.integrateddynamics.IntegratedDynamics";
            case "mekanism.progression" -> "mekanism.common.Mekanism";
            case "networking" -> "appeng.core.AppEng";
            case "nuclear" -> "nc.NuclearCraft";
            case "optimization" -> "art.arcane.satiscraftory.Satiscraftory";
            case "pneumatics" -> "me.desht.pneumaticcraft.PneumaticCraftRepressurized";
            case "projecte.progression" -> "moze_intel.projecte.PECore";
            case "projectred" -> mixinClassName.endsWith(".MenuClickMixin")
                    ? "mrtjp.projectred.core.ProjectRedCore" : targetClassName;
            case "psionic" -> "vazkii.psi.common.Psi";
            case "quantum" -> "com.acikek.qcraft.QCraft";
            case "storagous" -> "com.refinedmods.refinedstorage.RS";
            case "tconstruct.progression" -> "slimeknights.tconstruct.TConstruct";
            case "thermodynamics" -> targetClassName;
            case "tomsstorage.progression" -> "com.tom.storagemod.StorageMod";
            default -> null;
        };
        if (anchor == null) return true;
        try {
            var provider = MixinService.getService().getBytecodeProvider();
            provider.getClassNode("art.arcane.adapt.api.AdaptApi");
            if (!anchor.equals(targetClassName) && (group.equals("extremism")
                    || group.equals("integrator")
                    || group.equals("networking")
                    || group.equals("nuclear")
                    || group.equals("pneumatics")
                    || group.equals("psionic")
                    || group.equals("storagous"))) {
                provider.getClassNode(targetClassName);
            }
            provider.getClassNode(anchor);
            return true;
        } catch (ClassNotFoundException missing) {
            return false;
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read " + anchor, failure);
        }
    }

    @Override public void onLoad(String mixinPackage) { }
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) { }
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String target, ClassNode node, String name, IMixinInfo info) { }
    @Override public void postApply(String target, ClassNode node, String name, IMixinInfo info) { }
}
