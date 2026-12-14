# Elytra Cruise

A client-side Fabric mod for Minecraft that flies your elytra for you. Plan a route on Xaero's World Map and the mod handles takeoff, cruising and landing.

## Features

- **Cruise panel:** press Q to open it. The Cruise Y slider sets cruising height from 100 to 700 (default 320).
- **Flight plans:** with Xaero's World Map open, tap 1 to add a waypoint or hold 1 and move the pointer to draw a path. The first point is the start and the last is the landing spot. 2 undoes, 3 clears, 4 saves, 5 cycles through saved plans, 6 flies.
- **Saved plans** are stored per dimension under `config/elytra-cruise-plans`.
- **Automatic landing:** the planner searches for a safe landing site on dry land or in still water, and climbs to a safer height when the path needs it.
- **Emergency landing:** when elytra durability reaches 40 during a flight, the mod lands and blocks a new launch.
- **Debug view:** an overhead plot of the planner's search, showing rejected spots, good options, predicted paths, the target and the player.

## Requirements

- Minecraft 1.21.4, 26.2 or 26.3, with the matching build
- Fabric Loader 0.16.0 or newer, and Fabric API
- Java 21 (Java 25 for the 26.2 and 26.3 builds)
- Xaero's World Map for flight plans (Xaero's Minimap is optional)

## Notes

Landing checks were tested with offline simulations, not live servers. A route can still fail in game because of speed, lag, unloaded chunks or moving mobs, so stay at the controls, especially when landing in water.

## Author

BrokenLatchhook

Contact: broken@socialtap.social

## License

All rights reserved. See [LICENSE.md](LICENSE.md).
