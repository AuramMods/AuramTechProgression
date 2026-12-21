# Forging

Earn each unlock yourself. Ranks cost 3, 3 and 4 Knowledge before modifiers. The first rank also uses one Power. Use Alt + Adapt to pick an action and Ctrl + Adapt to mute its prompt.

## Cut to Shape (`forging/hammer_cadence`)

Mine a block with a suitable Tinker tool. Hold stone stairs offhand, aim at the foot of a wall and press Adapt. Repeat within five seconds to mine the steps for normal wear. At II, use a stone slab for an arch or a stone button for a round shaft. At III, hold a stick offhand and sneak + Adapt on up to 16 blocks of one wall. Mark the first block again to start over. Stand up and press Adapt at a new wall to rotate the saved cut.

## Molten Edge (`forging/heat_treat`)

Collect a cooled metal part. Aim your tool at a tank and press Adapt to spend 90 mB of molten metal. The next 16 blocks drop their furnace results where a recipe exists. At II, sneak + Adapt when dipping for 16 armor charges instead. Each melee hit on a monster with damageable armor spends one charge on one piece. At III, hold blaze powder offhand and sneak + Adapt at a block to spend the coat on a hot wall. It lasts one second per charge left.

## Spare Head (`forging/field_patch`)

Repair a Tinker tool. With a compatible head offhand, press Adapt to fit it and recover the old part. Wear stays on the tool. At II, sneak when fitting the head to carry the other one on the tool. Press Adapt with an empty offhand to flip. At III, put a full compatible set in your hotbar and hold paper offhand to change all parts together.

## Bowyer's Knot (`forging/true_draw`)

Hit a monster with a Tinker bow or crossbow. Press Adapt with the launcher and fire within 20 seconds. Each armed shot costs one string, even on a miss. Hit a wall within 16 blocks to stretch a tripwire from where you fired for 30 seconds. At II, arm another arrow and hit a second wall within 16 blocks of the first. At III, sneak + Adapt with the launcher to snap the cord and fling trapped monsters.

## Breakaway Plate (`forging/plate_temper`)

Make Plate armor. Wear it and hold an iron nugget. Press Adapt to escape a grab, cobweb or powder snow onto clear ground. At II, aim at a monster with a wall behind it to pin it for five seconds. Either move costs 8 durability. At III, press Adapt again during the pin to recall the plate and knock down monsters in its path.

## Slime Sling (`forging/slime_tread`)

Land a fall in Traveler's Boots or Slime Boots. Look sideways and press Adapt in the air to aim a bounce on landing within five seconds. At II, face an adjacent solid wall and press Adapt in midair to kick off it. Horizontal speed stays between 0.8 and 2.5 blocks per tick. Wait eight ticks between kicks. At III, sneak + Adapt in midair to launch nearby monsters on landing instead. Each launch or kick costs 2 durability.

## Verification

Run `ForgingFixture` from the isolated integration source set with Mantle and Tinkers' Construct. Check the server log for `FORGING PASS` after the casting table, paid repairs, cuts, smelted drops, launcher, pin and landing checks.
