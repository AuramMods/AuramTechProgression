# Thermodynamics

Learn each power through your own work. Spend 3, 3 and 4 Knowledge, with one Power for the first rank. Use Adapt for the action, Alt + Adapt to choose and Ctrl + Adapt to mute. These powers leave normal tool and machine costs alone.

## Cold Snap

Finish a Blast Chiller batch. Hold **one** snowball and press Adapt at your chiller to collect a charge. Aim at water and press again to freeze it for up to 20 seconds. At II, sneak + Adapt at a waterfall to lay up to eight spiral steps. At III, press Adapt at your ice to shatter it and push nearby monsters downstream.

## Heat Exchange

Generate power in your Dynamo. Hold a Fluid Reservoir offhand and press Adapt at the Dynamo. Every 40 RF generated leaves one tick of exhaust, up to 1,600 ticks. Hold raw food and sneak + Adapt to pay its furnace time for one serving. At II, press Adapt at a Blaze Burner under a Create boiler tank to feed it 100 ticks. At III, aim at a parked, loaded cart on straight or climbing rails. Adapt spends the whole reserve (at least 20 ticks) to launch it. A friend with Heat Sink II can fill the same reservoir.

## Flux Arc

Mine with a charged Fluxbore or Fluxsaw. Each use costs 200 RF. Press Adapt at an ore seam to light up to 24 exposed spaces for 20 seconds. At II aim at an armored monster to shock up to four armored targets. At III aim at an empty machine to draw up to 2,000 FE from an adjacent battery. Connect an output face to an input face.

## Rain Rail

Water a Thermal crop. With a Watering Can, press Adapt at a parked Fluid Tank Minecart. Face down the strip and repeat at farmland near a rail (up to four blocks horizontally and two vertically). Send the cart past that rail. Each pass waters up to eight crops for 100 mB of water each. At II mark up to four strips, each served by its nearest rail. At III skip fully wet soil. Below 800 mB the cart heads home along straight, level track and draws water from an adjacent tank. Stay within 32 blocks. Mark again after reconnecting or changing dimensions.

## Reversible Flow

Move fluid through your own Servo. With a Crescent Hammer, press Adapt at its face to drain up to a bucket from an attached machine back into the supply. This pauses the Servo for a minute. Press again to resume early. At II mark a drum with Adapt, then sneak + Adapt at the Servo to flush up to eight buckets. At III mark a second source with sneak + Adapt. Flush again to switch fluids once the line empties. Keep the line loaded, with at most 32 nodes. Filters and tank limits still apply.

## Air Line

Take a breath aboard a submerged Underwater Minecart. Park it, dismount and press Adapt with a lead to attach a hose. Hold the lead within 16 blocks to draw air. Press again to disconnect. At II, sneak + Adapt to reel yourself back along a clear path. At III another diver can attach their own lead and ride back with you.

## Verification

Run `ThermodynamicsFixture` on the isolated Forge server with `-Dthermodynamics.integration=true`. Include Thermal, Create, ProjectE and AuramEconomy. Check native transfers, heat accounting, two divers, the chiller and RF tool charges.
