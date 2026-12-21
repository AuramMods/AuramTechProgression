# Creationist dedicated-server fixture

Use **only a disposable world**. This fixture adds test players, gives them Knowledge and Power, advances time, modifies the world and stops the server. Do not add it to a distribution. It supplies a progression bootstrap only if AuramCore is absent.

Follow the [isolated build and replay instructions](../integrationTest/T02-T12-T20.md). Append `--case railhead` to the Python runner to run only T02, crossover 851 and scene 879. The full run already launches Railhead in its own JVM. Do not load `tech-gameplay-classes.jar` as a separate mod. The runner adds its classes to a fresh copy of the checksummed Tech jar without replacing the production mixin configuration.

Use the Java 17 dedicated server with Forge 47.4.10, Create 6.0.8, AuramAdapt 3.0.14, AuramInterface 1.0.1, AuramProgression and AuramAtmos 1.0.0, FTB Chunks 2001.3.6, FTB Library, FTB Teams and Architectury. Look for `RAILHEAD PASS` and no `Scenario failed` or `RAILHEAD FAIL` in the server log. Each assertion has a `RAILHEAD OK` label.

Use the migration API builds of Adapt and Progression. The fixture writes an old-format Adapt record under a fresh UUID and supplies a cannon receipt before login. It removes the receipt after login, ticks the embedded players and verifies that the registered legacy provider grants only the original unlock. Purchase, activation and build denial still apply.

With AE2 15.4.10 and GuideME 20.1.14 present, a second player opens a charged Wireless Terminal. The fixture checks an unlearned order, a disabled power and an unfunded upgrade. Work Order I sends a three-block checklist to the player. Work Order II sends a separate copy to the station. An empty terminal and a full chest must leave the ME cell alone. Clearing the chest lets the pending order deliver without a new request. Each checklist costs three stone and one terminal charge. The fixture moves the station stack to the mounted barrel. Create navigates to the cannon station and the cannon pays from the car. Without AE2 the fixture stocks the barrel directly. Use AE2 for the crossover audit.

The fixture tests departure and recall separately. It resets the bogeys to the source, removes the destination from the graph and restores it after the failed recall. A retry must leave the ME cell and terminal charge unchanged. It checks native navigation, the remaining two shots and fuel. The graph and block entities are constructed in the fixture. The chest handoff is explicit, not a test of an automated loader.

After unlinking the train, the fixture loads a two-block extension. Work Order III must refuse to follow the cannon from the remote station. With a chest beside the cannon, each new missing shot costs one stone and one charge. The fixture retries before each shot, checks the landed block and fuel, then retries after the plan finishes. The original 15 stone in the cell should now be seven.

The bridge test saves and recreates the cannon block entity mid-flight. A separate outpost tests an actual chunk unload. A second player claims the target after launch. The fixture waits for Forge’s unload event and chunk absence, reloads the cannon and checks that one shot remains suspended. Releasing the claim must allow one impact without a second debit. The fixture does not test a JVM restart, physical client input or anvil repair.

The runner collects `TEST-art.arcane.auram.playtest.RailheadIntegration.xml`, `railhead.log` and `railhead.json` under the printed `reports/` directory. Both scenarios use `art.arcane.auram.playtest.RailheadIntegration#gameplay`.
