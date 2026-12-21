# Psionic

Keep one CAD in your offhand. Sneak and use the named item in your main hand. Earn each unlock yourself. Ranks add to each other and cost 3, 3 and 4 Knowledge before modifiers. Each power uses one Power. The CAD still limits your spell. Previews cost no Psi.

- **Ghost Cast** (`efficient_focus`). Cast from your CAD. Use paper to trace the selected spell without firing it. At II freeze it with a book and inspect the pieces with a feather. At III aim a compass to test a ghost target. The trace shows trick inputs and stops at the first error. It does not run tricks or predict their effects.
- **Emergency Bullet** (`reserve_tuning`). Assemble a CAD with a battery and spend reserve. Use gunpowder to bank the full cost of the selected Basic bullet. Leave it socketed. Use flint to fire or a snowball to refund. If your battery fills up, make room and use the snowball again. At II toggle automatic fire with redstone dust. Falling three blocks or catching fire trips it. At III select a second Basic bullet and use a repeater. Bank the higher price. The second spell fires only if the first has no target.
- **Moving Geometry** (`lingering_constructs`). Conjure a block or light. Aim a stick at a creature to attach your last light. Stay within 32 blocks. At II point a piston to slide your last platform one block. At III stand on it and use a lead to follow the light. Repeat to unlink. The original expiry still applies.
- **Tool Memory** (`psimetal_tempering`). Trigger a Psimetal tool spell. Tap a block with the tool. Select a Basic bullet that reads Block Broken. Use an iron nugget to cast at that hit. At II tap another block to define a line up to 16 blocks long. At III use a gold nugget to cast down the line. Pay the full Psi cost per cast.
- **Event Horizon** (`sensor_capacitor`). Trigger an Exosuit spell. Check the last sensor event with a clock. At II use an armor stand to replay it against a dummy without firing. At III use a torch to cycle between requiring low light, requiring fire and clearing the extra check.
- **Orbit** (`loop_stabilizer`). Finish a Loopcast with two successful pulses. Sneak-use bamboo aimed at a block up to 24 blocks away. A miss anchors eight blocks ahead. Loopcast a spell that reads Focal Point and stay within 32 blocks of the point. Sneak-use string to clear it. At II mark a second point with bamboo. The loop travels between them. At III sneak-use a rail to mark a minecart. The loop follows it while you ride a minecart within eight blocks. Each pulse costs normal Psi.

## Verification

Run the isolated Forge fixture with Psi 102 and `-Dpsionic.integration=true`. `PsionicFixture` builds Basic and Loopcast spells, uses the CAD and tests the server controls. It does not exercise a rendered client or migration providers.
