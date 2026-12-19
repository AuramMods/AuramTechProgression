package art.arcane.auramtechprogression.contributors;

import art.arcane.auramtechprogression.compat.accounting.AccountingMilestoneTask;
import art.arcane.auramtechprogression.compat.accounting.AccountingProgress;
import art.arcane.auramtechprogression.compat.create.progression.CreationistMilestoneTask;
import art.arcane.auramtechprogression.compat.create.progression.CreationistProgress;
import art.arcane.auramtechprogression.compat.draconicevolution.DraconicMilestoneTask;
import art.arcane.auramtechprogression.compat.draconicevolution.DraconicProgress;
import art.arcane.auramtechprogression.compat.enderio.EnderMilestoneTask;
import art.arcane.auramtechprogression.compat.enderio.EnderProgress;
import art.arcane.auramtechprogression.compat.engineer.EngineerMilestoneTask;
import art.arcane.auramtechprogression.compat.engineer.EngineerProgress;
import art.arcane.auramtechprogression.compat.extremereactors.ExtremismMilestoneTask;
import art.arcane.auramtechprogression.compat.extremereactors.ExtremismProgress;
import art.arcane.auramtechprogression.compat.forging.ForgingMilestoneTask;
import art.arcane.auramtechprogression.compat.forging.ForgingProgress;
import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistMilestoneTask;
import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import art.arcane.auramtechprogression.compat.integrator.IntegratorMilestoneTask;
import art.arcane.auramtechprogression.compat.integrator.IntegratorProgress;
import art.arcane.auramtechprogression.compat.mekanism.MekanistMilestoneTask;
import art.arcane.auramtechprogression.compat.mekanism.MekanistProgress;
import art.arcane.auramtechprogression.compat.networking.NetworkingMilestoneTask;
import art.arcane.auramtechprogression.compat.networking.NetworkingProgress;
import art.arcane.auramtechprogression.compat.nuclear.NuclearMilestoneTask;
import art.arcane.auramtechprogression.compat.nuclear.NuclearProgress;
import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsMilestoneTask;
import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsProgress;
import art.arcane.auramtechprogression.compat.projecte.EquivalenceMilestoneTask;
import art.arcane.auramtechprogression.compat.projecte.EquivalenceProgress;
import art.arcane.auramtechprogression.compat.projectred.ElectricianMilestoneTask;
import art.arcane.auramtechprogression.compat.projectred.ElectricianProgress;
import art.arcane.auramtechprogression.compat.psionic.PsionicMilestoneTask;
import art.arcane.auramtechprogression.compat.psionic.PsionicProgress;
import art.arcane.auramtechprogression.compat.quantum.QuantumMilestoneTask;
import art.arcane.auramtechprogression.compat.quantum.QuantumProgress;
import art.arcane.auramtechprogression.compat.satiscraftory.OptimizationMilestoneTask;
import art.arcane.auramtechprogression.compat.satiscraftory.OptimizationProgress;
import art.arcane.auramtechprogression.compat.storagous.StoragousMilestoneTask;
import art.arcane.auramtechprogression.compat.storagous.StoragousProgress;
import art.arcane.auramtechprogression.compat.thermal.ThermodynamicsMilestoneTask;
import art.arcane.auramtechprogression.compat.thermal.ThermodynamicsProgress;
import art.arcane.auram.rf.RfInterop;
import art.arcane.auramprogression.api.Families;
import art.arcane.auramprogression.api.Family;

import java.util.List;

public final class TechFamilies {
    private TechFamilies() {}

    public static void contribute() {
        Families.add(new Family("auram:enderneering", 8, List.of("enderio"),
                TechFamilies.class, true, () -> {
                    EnderProgress.install();
                    RfInterop.setEnderObserver(EnderProgress::observeRoute);
                },
                registrar -> EnderProgress.register(registrar), () -> EnderMilestoneTask.register(),
                player -> EnderProgress.discover(player), (player, proof) -> EnderProgress.has(player, proof)));
        Families.add(new Family("auram:mekanist", 12, List.of("mekanism"),
                TechFamilies.class, true, () -> MekanistProgress.install(),
                registrar -> MekanistProgress.register(registrar), () -> MekanistMilestoneTask.register(),
                player -> MekanistProgress.discover(player), Family.NO_PROOF));
        Families.add(new Family("auram:forging", 13, List.of("tconstruct"),
                TechFamilies.class, true, () -> ForgingProgress.install(),
                registrar -> ForgingProgress.register(registrar), () -> ForgingMilestoneTask.register(),
                player -> ForgingProgress.discover(player), Family.NO_PROOF));
        Families.add(new Family("auram:accounting", 14, List.of("toms_storage"),
                TechFamilies.class, true, () -> AccountingProgress.install(),
                registrar -> AccountingProgress.register(registrar), () -> AccountingMilestoneTask.register(),
                player -> AccountingProgress.discover(player), Family.NO_PROOF));
        Families.add(new Family("auram:industrialist", 16, List.of("industrialforegoing"),
                TechFamilies.class, true, () -> IndustrialistProgress.install(),
                registrar -> IndustrialistProgress.register(registrar), () -> IndustrialistMilestoneTask.register(),
                Family.NO_DISCOVERY, Family.NO_PROOF));
        Families.add(new Family("auram:creationist", 17, List.of("create"),
                TechFamilies.class, true, () -> CreationistProgress.install(),
                registrar -> CreationistProgress.register(registrar), () -> CreationistMilestoneTask.register(),
                player -> CreationistProgress.discover(player), (player, proof) -> CreationistProgress.has(player, proof)));
        Families.add(new Family("auram:draconic", 19, List.of("draconicevolution"),
                TechFamilies.class, true, () -> DraconicProgress.install(),
                registrar -> DraconicProgress.register(registrar), () -> DraconicMilestoneTask.register(),
                Family.NO_DISCOVERY, Family.NO_PROOF));
        Families.add(new Family("auram:electrician", 21, List.of("projectred_core"),
                TechFamilies.class, true, () -> ElectricianProgress.install(),
                registrar -> ElectricianProgress.register(registrar), () -> ElectricianMilestoneTask.register(),
                Family.NO_DISCOVERY, Family.NO_PROOF));
        Families.add(new Family("auram:psionic", 23, List.of("psi"),
                TechFamilies.class, true, () -> PsionicProgress.install(),
                registrar -> PsionicProgress.register(registrar), () -> PsionicMilestoneTask.register(),
                Family.NO_DISCOVERY, Family.NO_PROOF));
        Families.add(new Family("auram:integrator", 24, List.of("integrateddynamics"),
                TechFamilies.class, true, () -> IntegratorProgress.install(),
                registrar -> IntegratorProgress.register(registrar), () -> IntegratorMilestoneTask.register(),
                Family.NO_DISCOVERY, Family.NO_PROOF));
        Families.add(new Family("auram:pneumatics", 25, List.of("pneumaticcraft"),
                TechFamilies.class, true, () -> PneumaticsProgress.install(),
                registrar -> PneumaticsProgress.register(registrar), () -> PneumaticsMilestoneTask.register(),
                Family.NO_DISCOVERY, Family.NO_PROOF));
        Families.add(new Family("auram:nuclear", 26, List.of("nuclearcraft"),
                TechFamilies.class, false, () -> NuclearProgress.install(),
                registrar -> NuclearProgress.register(registrar), () -> NuclearMilestoneTask.register(),
                Family.NO_DISCOVERY, Family.NO_PROOF));
        Families.add(new Family("auram:storagous", 29, List.of("refinedstorage"),
                TechFamilies.class, true, () -> StoragousProgress.install(),
                registrar -> StoragousProgress.register(registrar), () -> StoragousMilestoneTask.register(),
                player -> StoragousProgress.discover(player), Family.NO_PROOF));
        Families.add(new Family("auram:networking", 31, List.of("ae2"),
                TechFamilies.class, true, () -> NetworkingProgress.install(),
                registrar -> NetworkingProgress.register(registrar), () -> NetworkingMilestoneTask.register(),
                player -> NetworkingProgress.discover(player), (player, proof) -> NetworkingProgress.has(player, proof)));
        Families.add(new Family("auram:engineer", 33, List.of("immersiveengineering"),
                TechFamilies.class, false, () -> EngineerProgress.install(),
                registrar -> EngineerProgress.register(registrar), () -> EngineerMilestoneTask.register(),
                player -> EngineerProgress.discover(player), (player, proof) -> EngineerProgress.has(player, proof)));
        Families.add(new Family("auram:quantum", 34, List.of("qcraft"),
                TechFamilies.class, false, () -> QuantumProgress.install(),
                registrar -> QuantumProgress.register(registrar), () -> QuantumMilestoneTask.register(),
                Family.NO_DISCOVERY, Family.NO_PROOF));
        Families.add(new Family("auram:equivalence", 38, List.of("projecte"),
                TechFamilies.class, true, () -> EquivalenceProgress.install(),
                registrar -> EquivalenceProgress.register(registrar), () -> EquivalenceMilestoneTask.register(),
                player -> EquivalenceProgress.discover(player), Family.NO_PROOF));
        Families.add(new Family("auram:optimization", 39, List.of("satiscraftory"),
                TechFamilies.class, true, () -> OptimizationProgress.install(),
                registrar -> OptimizationProgress.register(registrar), () -> OptimizationMilestoneTask.register(),
                player -> OptimizationProgress.discover(player), Family.NO_PROOF));
        Families.add(new Family("auram:extremism", 43, List.of("bigreactors", "zerocore"),
                TechFamilies.class, true, () -> ExtremismProgress.install(),
                registrar -> ExtremismProgress.register(registrar), () -> ExtremismMilestoneTask.register(),
                player -> ExtremismProgress.work(player, "discovery", 0, "origin", 0, 0), Family.NO_PROOF));
        Families.add(new Family("auram:thermodynamics", 45, List.of("thermal"),
                TechFamilies.class, true, () -> ThermodynamicsProgress.install(),
                registrar -> ThermodynamicsProgress.register(registrar), () -> ThermodynamicsMilestoneTask.register(),
                Family.NO_DISCOVERY, Family.NO_PROOF));
    }
}
