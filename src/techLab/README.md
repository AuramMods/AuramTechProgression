# Full-pack Tech gameplay

From Tech, set `JAVA_HOME` to a JDK 17 home. Use Python 3.11 or later. Point `PACK` at an Auram checkout, `MANIFEST` at the coordinated candidate checksums, and `PROGRESSION` and `ATMOS` at the corresponding source checkouts with compiled classes. Choose unused output directories outside the source trees.

```sh
python3 -B src/techLab/build.py "$KIT" --pack "$PACK" --manifest "$MANIFEST" \
  --progression-classes "$PROGRESSION/build/classes/java/main" \
  --atmos-classes "$ATMOS/build/classes/java/main" --offline
python3 -B "$KIT/verify.py" "$RESULTS" --pack "$PACK"
```

The builder copies the Gradle wrapper, private JUnit project, runner and verified candidates. It uses the manifest's Adapt jar for compilation. Without local class overrides, Tech resolves its pinned releases. Omit `--offline` to fetch missing Forge dependencies. Compilation uses a private copy of Tech and a separate project cache. Neither the generated fixture nor the candidate snapshots belong in an instance.

`fixtures.py` adapts the eight standalone `src/integrationTest` fixtures for one server. It moves them into the pack playtest package to avoid Forge split packages, bridges package-private calls, records real assertions and costs, and inserts Freight, Rescue and Plume at their gameplay steps. The generated `java/` is part of the kit for review. Changes to standalone fixtures may require updating these transformations and `effects.tsv`.

## Replay

Run from the generated kit. `verify.py` uses the bundled wrapper and `JAVA_HOME/bin/java` or `java` on PATH. Override with `--gradle` or `--java`. To test another set without rebuilding, run:

```sh
python3 -B verify.py "$RESULTS" --manifest "$MANIFEST" --pack "$PACK"
```

Use SHA-256 lines like `candidates.sha256`: digest, two spaces, then an absolute path or a path relative to the manifest. Use the actual reobfuscated Auram jars. Supply the coordinated set together, not just a replacement Tech jar against an older Adapt. Omitted mods use the staged pack versions. To replay the included snapshots, omit `--manifest`. Use `--groups T01,T04,T05` for just the three crossover lines, or a single group such as `--groups T08` for the Circuit Survey scene.

The pack must have `minecraft/mods`, `server/libraries`, `server_config.conf`, `scripts/chronos.py`, `scripts/adapt_coverage.py` and Git object `d6cd1420a75fd84d31a5ce38528997e18dcf175f`. Use Python 3.11+, the local Prism text2speech library expected by `chronos.py`, and cached Gradle and JUnit 4.13.2 dependencies. Gradle uses the private `junit` project and a results-local cache and build directory. Its test JVM starts `run.py` once via JUnit `@BeforeClass`. The XML case times do not include the server boot and gameplay in that setup step. `junit.log` records the time spent launching and running Forge. Follow `launch.log` and `server/chronos-*/console.log` for progress.

The runner stages the pack's normal dedicated-server distribution, not the minimal mod set. It replaces jars by Forge mod ID only in the copy. It validates manifest digests, staged bytes and Forge's loaded candidate hashes. Forge runs headless, loopback only, port 0, Java 17, Minecraft 1.20.1, Forge 47.4.10, seed 104729, fresh flat world. The lab uses `-Dauram.techLab`, not `-Dauram.playtest`. One group finishing does not stop the others. A failed group leaves a `.failure` file instead of a `.trace`.

## Read the evidence

- `coverage.json` maps each approved original ID to `unlock`, `purchase`, `I`, `II`, `III` and `off` JUnit keys. The three `pair:` entries and `scene:880` each have one `scenario` key. `checks.tsv` adds the source line, title and fixture group. Use these as inputs to the owning ledger process. This kit never writes the shared ledger.
- `xml/TEST-art.arcane.auram.playtest.TechGameplayTest.xml` is the Gradle JUnit output. The runner uses `approved()` and `passed_tests()` from the pack to check the ID set and resolve those keys. Expect 270 power cases plus four scenario cases for the default groups. Do not merge `partial.json` as completed coverage.
- `proof/lab.json` lists the pack Git HEAD, startup command, staged mod hashes and staged config, defaultconfigs and KubeJS file hashes. HEAD alone is not an identifier for the uncommitted pack. `proof/verified.json` lists the candidates and fixture. `proof/adapt-loaded.tsv` records the Auram and Adapt jars read through Forge ModList. `proof/receipts.json` covers the launch manifest, console, loaded hashes and traces at shutdown.
- `proof/T*.trace` uses tab-separated ticks, event and fields. `denied` records a rejected paid attempt and the player. `paid` records ID, rank, live enable/disable/restore results, payer, Knowledge spent and Power delta. `check` records an assertion label after it passed, or a measured value. Labels such as `live mutation` are failure messages in the original assertion, not statements that mutation occurred. Read the matching check in `java/` for the predicate. `effects.tsv` selects required labels within each purchase interval and across each scenario.
- Recheck an existing run without rebooting: `python3 -B verify.py "$REVIEW" --receipts "$RESULTS/server" --pack "$PACK"`. Use the same groups, fixture and candidates. This is a receipt review, not a new gameplay run.

## What ran

`java/` contains the full-pack versions of the eight scoped Tech fixtures and the crossover drivers. They share a disposable world, use embedded server players with distinct profiles, select Kitchen Sink and seed XP, Knowledge, machines and materials. Some scenarios advance ticks directly, place machines via Forge events, call server hooks or set up controlled inputs. Purchases use the real paying API. Each ID must be unavailable to its payer before proof and to a different player, then earn three paid ranks at 3/3/4 Knowledge and 1/0/0 Power. `off` tests the live family benefit gate on all three ranks, not a second physical playthrough of each action. Specific fixtures also test disabled behavior against machine or world state.

- T01 `pair:851`: Work Order reads a bridge plan and supplies the station chest. A fixture loader transfers the actual contents through Create's mounted item handler. A second player earns Railhead by landing a paid shot. A constructed Create graph and station targets exercise a missing train, a derailed train, native train navigation, cannon reloads and three paid bridge blocks. This does not test automated loaders or a player-built rail network.
- T04 `pair:852`: Obelisk launches consume fluid and fireworks, set an exact 6,000-tick local expiry and preserve global rain. The test observes the wind response of a 64-sail Create mill driving a rope pulley, a seated villager rising and a second player's IE trolley delivering one crate with four apples. The expiry assertion checks the live deadline, not a five-minute wall-clock wait.
- T05 `pair:850`: A scout uses a Geiger counter and receives a hot Fallout Survey packet. The fixture seeds an unrelated leak and local wind and raises fuel heat on an active Extreme Reactors controller. The operator sees a rising trend, triggers the 800 °C alarm and shuts the reactor down. The plume persists. Clean Room redirects two running borax scrubbers and checks measured removal without double coverage.
- T08 `scene:880`: A working display fails after a bad divisor. Circuit Survey traces the error, previews the correction without live changes or XP, compares native reader and wrench behavior and proves the actual correction.

These are server gameplay tests, not GUI, shader, human key input, independent network clients, all-origin coverage or a full migration pass. Rerun on the final coordinated set before recording delivery.
