# AuramTechProgression

AuramTechProgression contributes 20 tech families to AuramProgression. It owns their Adapt content, game events, XP hooks, quest integration and icons.

Install `AuramTechProgression-1.0.1.jar` on both sides with AuramCore 1.0.439 or later, AuramProgression 1.0.1 or later, AuramInterface 1.0.0 or later, AuramAtmos 1.0.1 or later. Older releases of Core already include this functionality. If installed, AuramAdapt must be 3.0.15 or later. With Adapt present, `TechFamilies` registers descriptors during mod construction. AuramProgression activates them in the original order, skipping families with missing dependencies. Add new families in this repository without editing Core.

Build for Minecraft 1.20.1 and Forge 47.4.10 with Java 17 and `./gradlew clean build --no-daemon`. Publish the reobfuscated `AuramTechProgression-<version>.jar` from `build/libs`, not a development or slim jar. Set `mod_version` in `gradle.properties` for later releases.

## Families

| Family | Skill ID | Requires |
|---|---|---|
| Ender | `auram:enderneering` | enderio |
| Mekanist | `auram:mekanist` | mekanism |
| Forging | `auram:forging` | tconstruct |
| Accounting | `auram:accounting` | toms_storage |
| Industrialist | `auram:industrialist` | industrialforegoing |
| Creationist | `auram:creationist` | create |
| Draconic | `auram:draconic` | draconicevolution |
| Electrician | `auram:electrician` | projectred_core |
| Psionic | `auram:psionic` | psi |
| Integrator | `auram:integrator` | integrateddynamics |
| Pneumatics | `auram:pneumatics` | pneumaticcraft |
| Nuclear | `auram:nuclear` | nuclearcraft |
| Storagous | `auram:storagous` | refinedstorage |
| Networking | `auram:networking` | ae2 |
| Engineer | `auram:engineer` | immersiveengineering |
| Quantum | `auram:quantum` | qcraft |
| Equivalence | `auram:equivalence` | projecte |
| Optimization | `auram:optimization` | satiscraftory |
| Extremism | `auram:extremism` | bigreactors, zerocore |
| Thermodynamics | `auram:thermodynamics` | thermal |
