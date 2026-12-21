# Accounting

Earn each unlock yourself. Ranks cost 3, 3 and 4 Knowledge before modifiers. The first rank uses one Power. Use Alt + Adapt to pick an action and Ctrl + Adapt to mute its prompt. Samples, paper and compasses stay in your hands.

Use loaded chests and barrels within 72 blocks in the same dimension. The powers check access, locks and filters. They inspect up to 128 handlers and 2,048 slots. They skip storage without a physical container they can verify. Leaving the dimension, dying or logging out clears your receipts, lists, marks and alerts. A hopper on order stays stopped until you give it another order or reapply its filter.

## Posting Slip (`accounting/posting_slip`)

Deposit through a terminal. At I, see the item and amount. Only a fully traced deposit gives a receipt with amounts and coordinates for each chest. At II, use that receipt by pressing Adapt with paper at the terminal to take back your last deposit. At III, press Adapt with paper at another chest to reroute that deposit instead. Stay in reach of the original terminal. Each slot must still hold the same item and count. Leave enough room for the full delivery.

## Network Survey (`accounting/network_survey`)

Read an Inventory Connector with storage attached. Hold a sample and press Adapt at that connector. White sparks mark matching stock. Read the count and open slots in chat. At II, look for flames at cable ends within 16 blocks. Chat distinguishes a blocked filter from a disconnected inventory. At III, press Adapt with a compass at a destination chest on the network. Sneak + Adapt with the sample at the connector to queue up to one stack from the first stranded store. Repair the route within one minute. Marking a new destination cancels the move.

## Stock Clerk (`accounting/scheduled_dispatch`)

Run your Basic Inventory Hopper until it moves an item. Feed it from a network and set a filter that accepts your list. Hold paper offhand. Aim at the hopper and press Adapt with a stack to set that item's quantity. List up to nine items. Empty your main hand and press Adapt to start packing. The hopper moves one item at a time at normal speed, then stops. At II, sneak when starting to pack only what the crate lacks. At III, face the hopper into a Create Portable Storage Interface and start a list before a contraption docks. Keep it docked until the order finishes.

## Steady Signal (`accounting/steady_signal`)

Make a configured Level Emitter change its output. Set the low count in the emitter. Hold more of the same item and press Adapt there to set the high count. For example, use Less Than 4 with a stack of 7. The lamp comes on at 3 and stays on until stock reaches 7. At II, a departing minecart gives you three seconds before a shortage trips the signal. At III, press Adapt with a compass at your filtered hopper feeding the monitored crate. Sneak when setting the high count to refill the crate each time stock falls below the low count. Press Adapt empty-handed at the emitter to reset the threshold. Reapply the hopper filter to resume normal transfers.

## Stock Watch (`accounting/portable_desk`)

Open a terminal with a Wireless Terminal. Keep the device in your main hand and stay in range. Aim the basic model at the terminal, or use an advanced model bound to it. Press Adapt with a sample offhand to pin its live count. The prompt shows LOW below the sample size. Pin up to six items. Sneak + Adapt with the sample offhand to unpin it. At II, empty your offhand and press Adapt to pull up to one stack of the last pin. At III, mark your filtered hopper on this network with a compass and Adapt. Hold the device again and sneak + Adapt with an empty offhand to top up its crate to the pinned counts. Keep the device connected while the hopper works.

## Verification

Run `AccountingFixture` with Tom's Simple Storage and Create on a disposable Forge server. Check for `ACCOUNTING PASS` after real terminal deposits, split receipt rollback, filter changes, hopper packing, emitter cycles, wireless pulls and docked storage transfers.
