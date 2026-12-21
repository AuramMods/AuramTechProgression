# Electrician (Project Red)

Earn each unlock yourself. Buy ranks for 3, 3 and 4 Knowledge before modifiers. Keeping a power active uses one Power, regardless of rank. Keep the tool in your main hand. Offhand items select actions unless the action installs a gate. Normal durability, charge and fabrication costs still apply.

| Power and unlock | I | II | III |
| --- | --- | --- | --- |
| Live Bypass: adjust a gate | Sneak-use a screwdriver with redstone offhand to bridge a simple logic gate. Any high input drives the output. Repeat to release. Each adjustment costs a screwdriver use. | Sneak-use the screwdriver with a Buffer Gate offhand to lift a bridged single-output gate. Stay within 32 blocks to hold its output. | Sneak-use the screwdriver on the Buffer with a simple replacement gate offhand. Hold both until the inputs stay quiet for a tick. |
| Grid Surveyor: probe a wired circuit | Probe with a Multimeter for directions, bundled signals and conductor load. | Hold dye offhand to trace one channel to its source. The trace checks up to 64 surface wires within 32 blocks. | Sneak while probing to wait up to ten seconds for a pulse. Compare arrival times in chat and watch for flame markers on late branches. |
| Pocket Remote: charge a battery or screwdriver in a Charging Bench | Sneak-use a battery on a lever. Use it in air within 64 blocks to flip the lever for 10 charge. | Sneak-use the battery on a bundled cable with dye offhand. Use it in air to pulse that color for four ticks. | Use the battery in air with a book offhand to start or stop recording. Link and fire up to 16 actions. Use paper offhand to replay. Pay for each action. |
| Mask Overlay: plot a photomask | Sneak-use a mask on a Fabricated Gate to compare layouts. Replot older designs that lack layout data. | Check red markers and chat coordinates for crossed traces or missing gates. | Hold paper offhand for a parts list of the matching section. |
| Test Bench: make a working die | Sneak-use a die on a Fabricated Gate to record 20 ticks. Use it in air to simulate the first pulse from reset. | Hold a clock offhand to advance one tick per use. | Use the die in air with paper offhand to save a passing replay. Check later revisions against it. |
| Socket Board: package a Fabricated Gate | Sneak-use a spare with matching ports on an installed gate. Hold the spare within 32 blocks to compare live outputs. | Sneak-use the spare on the gate with a lever offhand to switch which circuit drives the wires. | Sneak-use the spare with a comparator offhand. A passing spare takes over if the installed gate fails your saved test. Put away the spare to disconnect. |

For fabrication credit, insert the blank mask, wafer or die through the machine menu. Taking someone else's output does not count. Probes and simulations have no charge cost or cooldown. Links and live tests are session controls, not chunk loaders.

## Dedicated-server check

In a disposable test build include `src/integrationTest/java/art/arcane/auramtechprogression/compat/projectred` and the Project Red mixins. Start Forge with `-Delectrician.integration=true`, the Project Red modules, their dependencies and the Auram progression stack without AuramCore. The fixture installs Progression, logs in two test players, and stops the server after `ELECTRICIAN PASS` or `ELECTRICIAN FAIL`. It changes the test world. Never include fixture classes in the release jar.
