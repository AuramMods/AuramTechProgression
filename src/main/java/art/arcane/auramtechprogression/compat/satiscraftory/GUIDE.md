# Optimization

For Adapt actions, hold a redstone torch offhand. Aim at the device with the main-hand item listed here and press Adapt. Alt+Adapt picks an action. Ctrl+Adapt mutes it. Use your own hardware for production and routing. Keep the line within 32 blocks. Ranks cost 3, 3 and 4 Knowledge before modifiers, with one Power for the first rank. RF costs and break speed stay unchanged.

## Smoke Signals

Smelt an item. When your Smelter refuses an item, two puffs mean a jam and a hiss means low power. Alerts need no torch and repeat at most once every two seconds per Smelter. At II press Adapt with a compass at the Smelter to trace the line. At III hold a Redstone Lamp and press Adapt at a placed Redstone Lamp to link it. Two short flashes mean a jam. One long flash means low power.

## Line Change

Finish a crafting job. Use a book to save the current recipes on a connected line of up to 24 devices. At II use paper on the same line to return old inputs to your inventory and restore those recipes. Finish partly paid batches first. At III sneak with paper to set the output count by stack size. The selected machine finishes the last whole batch before the line switches back. Leave room for the leftover inputs.

## Production Staging

Run an Assembler or Manufacturer. Use a hopper to toggle staging on each crafter. Feed a barrel above it instead of filling the machine directly. It draws the exact ingredients for one complete batch. II lets you sneak with a sample output to queue a different recipe. Its ingredients wait in the barrel. At III up to 12 staged machines share barrels. The oldest ready order draws first.

## Belt Rider and Pit Stop

Pick up moving cargo. Stand beside the belt and press Adapt with a feather to ride. Sneak to stop. At II face an outgoing belt to cross a splitter. Leave headroom. At III while riding, aim a lead at passing cargo and press Adapt to take one item into your inventory. Keep the torch offhand. Repeat at another belt to send the item on.

Dismantle a belt for Pit Stop. Use shears at the start of a loaded span to lift it. Keep the dropped belt and rebuild normally. Use shears again at the empty span to restore its cargo in order. II allows a different route at least as long as the first in the same dimension. At III use a repeater on a matching parallel belt one block away to connect it to the old ports for one minute. Repeat to stop. Lifted cargo survives logout, unlike temporary line settings.

## Traffic Control

Route an item through a Smart Splitter. Use a compass to trace a queued item. At II use a lever to divert traffic through an existing Overflow lane for a minute. At III press Adapt with redstone dust at two or more output faces. Each stack size sets that face's share for connected splitters for one minute. Two dust on the center face and one on the right give a 2:1 mix. Filters still apply. Press Adapt with a lever to reset the mix.

## Verification

The disposable dedicated-server entry point is `OptimizationFixture` with `-Doptimization.integration=true`.
