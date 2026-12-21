# Storagous

Each power costs 3, 3 and 4 Knowledge before modifiers. Only the first rank uses Power. Use a working, accessible Grid. These powers do not change bus or crafting speed, wireless range or battery costs.

## Sorting Pouch

Move stock through your own Importer or Exporter. Hold an Improved Processor offhand and sneak-use a sample on an Importer. Repeat to forget it. Open a Grid on the same network to send matching new pickups to the inventory facing the Importer. The items stay in your inventory until they fit and pass its filter. Rank II allows eight routes. At III open a charged Wireless Grid in range to dock, paying the usual insertion cost per stack.

## Loadout Disk

Move stock through your Disk Manipulator. With an Improved Processor offhand, sneak-use the top of a Grid to save your hotbar. Use a side to exchange it. Leave space for outgoing items. Rank II saves armor, food and energy tools too. Wear and charge must match. At III use the bottom face to request missing supplies from the Crafter. Swap when ready.

## Rain Check

Complete an autocraft in your Crafter. Hold a Pattern offhand and sneak-use a sample output on the Grid. Your stack size sets the requested count. Stay within eight blocks for up to a minute. Repeat to check or start, or use an empty main hand to cancel. II lists missing parts. III reserves incoming stock and starts automatically. One reservation per network, up to 128 parts.

## Signal Trail and Network Magnet

Open a Wireless Grid for Signal Trail. Keep it linked and offhand. Sneak-use a compass on a block to read your coverage margin for a minute. At II use a feather for the nearest transmitter’s offset. At III use a Wireless Transmitter to sample its base radius at your feet. White points mark new coverage. The survey checks up to 8,192 nodes and 256 loaded transmitters.

Spend wireless charge to unlock Network Magnet. With that Wireless Grid offhand and in range, sneak-use a sample on its Grid. New matching pickups go to storage unless tagged for an Importer. Repeat to stop or choose a different sample to replace it. At II select a stack of at least two identical items to keep one full stack and send only the excess. At III this mode also tops up the selected food, arrows or blocks from storage. Each transfer spends wireless charge. Only saved loadouts survive logout or dimension changes.

## Verification

Run the isolated `StoragousFixture` with `-Dstoragous.integration=true`. It uses a powered Refined Storage network, barrels, two Importers, disk migration, a Crafter and a linked Wireless Grid.
