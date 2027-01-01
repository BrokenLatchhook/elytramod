<div align="center">

<img src="icon.png" alt="Elytra Cruise" width="160" height="160">

# Elytra Cruise

**Plan a route on the map. Let your elytra do the rest.**

A client-side Fabric mod that flies your elytra for you - takeoff, cruise and landing - along routes you draw on Xaero's World Map.
WARNING- THIS MOD IS MADE WITH THE USE OF AI. I DO NOT KNOW HOW TO CODE IN JAVA. I assure that each version is heavily tested across all features manually though.

[![Release](https://img.shields.io/github/v/release/BrokenLatchhook/elytramod?style=for-the-badge&color=8a5cf6&label=release)](https://github.com/BrokenLatchhook/elytramod/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/BrokenLatchhook/elytramod/total?style=for-the-badge&color=22c55e)](https://github.com/BrokenLatchhook/elytramod/releases)
![Minecraft](https://img.shields.io/badge/Minecraft-1.21.4%20%7C%2026.2%20%7C%2026.3-62b47a?style=for-the-badge)
![Loader](https://img.shields.io/badge/Loader-Fabric-dbd0b4?style=for-the-badge)
![Side](https://img.shields.io/badge/Side-Client-3b82f6?style=for-the-badge)

[Download](https://github.com/BrokenLatchhook/elytramod/releases/latest) · [Features](#-features) · [Controls](#-controls) · [Install](#-installation)

</div>

---

## ✨ Features

| | |
|---|---|
| 🗺️ **Flight plans** | Click waypoints or draw a path straight on Xaero's World Map. |
| 💾 **Saved plans** | Save, cycle and reuse routes, stored per dimension in `config/elytra-cruise-plans`. |
| ⏯️ **Resume route** | Stopped halfway? Fly on from the nearest part of the route that is left, even after a relog or restart. |
| 🔄 **Hold** | Circle a spot until you say land - for scouting or waiting on a friend - on about 3 rockets a minute. |
| 🛬 **Automatic landing** | Searches for a safe spot on dry land or still water, and climbs when the path needs it. |
| 🆘 **Evacuation** | One command to escape a fight: takes off or boosts at once, dodges obsidian, end crystals, respawn anchors and lone blocks, flies far from enemies, then lands safely. |
| 🚨 **Emergency landing** | Lands when elytra durability hits 40 and blocks a new launch. |
| 🔥 **Nether mode** | Flies through the caves *under* the Nether roof with 3D pathfinding: around walls, over lava, and down to a safe landing. |
| 🍃 **Eco mode** | Play something else while you fly: tabbed out, the flight goes on but the world is drawn only once a second. |
| 🔔 **Notifications** | Desktop notifications when a flight lands, stops, evacuates or needs you. |
| 📒 **Flight log** | Every flight's distance, time, rockets and how it ended, with totals. |
| 🎚️ **Cruise panel** | Press <kbd>Q</kbd> to set cruise height from 100 to 700 (default 320). Height, Turbo, Riptide, Humanize, the restock amount, the hold radius, Eco mode and Notifications are remembered between restarts; Nether mode is not. |
| 🔍 **Debug view** | Overhead plot of the planner's search: rejected spots, options, predicted paths and target. |

## 🎮 Controls

With Xaero's World Map open:

| Key | Action |
|:---:|---|
| <kbd>1</kbd> | Tap to add a waypoint, hold and move to draw a path |
| <kbd>2</kbd> | Undo |
| <kbd>3</kbd> | Clear |
| <kbd>4</kbd> | Save plan |
| <kbd>5</kbd> | Cycle saved plans |
| <kbd>6</kbd> | Fly |
| <kbd>Q</kbd> | Open the cruise panel |

The first point is the start; the last is the landing spot.

### 🔄 Hold

| Trigger | Action |
|:---:|---|
| **Hold** in the cruise panel | Circle here, or fly to the X / Z target and circle there; set the radius (48 to 200 blocks) |
| `/elyhold` | Take off if needed and circle here |
| Hold key | The same, and in the middle of a cruise or route it circles right there; press it again to fly on. Unbound by default - set it in Controls → Elytra Cruise |
| <kbd>Q</kbd> or `/elyhold land` | Stop circling and land at the hold point |

A hold climbs on one rocket and glides back down, so it drifts between the cruise height and about 50 blocks above it. With a cruise height below 320 it looks at what stands on the circle first and stays 12 blocks above it, as far as the chunks are loaded; where they aren't, it dodges and climbs like a low cruise. It lands by itself when only the rockets a safe landing needs are left, and it makes pitstops like any flight and then goes back to circling. Opening chat or a menu stops it, as it does any flight.

### ⏯️ Resume

**Resume** in the cruise panel or `/elyresume` flies the last unfinished route on. It continues with the point the flight was heading for, or a later one if you have moved much closer to that part of the route. It is offered only in the world or server and dimension the route was started in, and is forgotten once the route lands at its end.

### 🔥 Nether mode

On top of the Nether roof, flights work as they do anywhere else. **Under** it, switch on **Nether** in the cruise panel first. A big red warning asks you to confirm whenever you aren't standing on the roof, because this is the most dangerous way to fly: one crash or one dip into lava can cost you everything you carry. The mode is off again after a restart.

A flight then finds its way through the caves as it goes. It remembers the terrain it has seen, plans a new path about twice a second, and tries out every maneuver on Minecraft's own flight physics before making it, for early and late rockets alike. It lands on solid, harmless ground near the target. If there is none close by, it lands a little further off and says so.

- **Before you start:** stand somewhere open, at least 4 blocks high. Bring a rocket for every 70 blocks and a few more; rockets with flight duration 1 are the easiest to steer. Leave valuables at home, and drink fire resistance if you have it.
- **It lands early** at the nearest good spot when elytra durability drops to 60 and there is no good spare in your inventory to swap in, when 4 rockets are left, when rockets don't work on the server, or when there is no way on.
- **It refuses to start** where there is no room to take off, and names a better place nearby if it finds one.
- **To stop it**, press <kbd>Q</kbd>. Sneaking doesn't stop it, and an open chat or menu is closed after three seconds, so that nobody drops into lava by accident. Pausing a singleplayer world pauses the flight too.
- Holding, airshows, the bailout test and buying rockets in mid-air don't work under the roof. Pitstops and evacuations do.

### 🍃 While you're away

Both are off at first; turn them on under **More** in the cruise panel. With either one on, tabbing out no longer opens the pause menu during a flight, which would stop it. Under the Nether roof it never does.

**Eco mode** makes room for another game on the same PC. While Minecraft is in the background, it draws the world once a second instead of every frame, also when you aren't flying. With Minecraft in front, flights run at up to 30 FPS. The flight itself works as always, 20 times a second. View distance isn't changed, because the flight reads the terrain from loaded chunks. Replays are always drawn in full. Other mods' own background work, such as Distant Horizons building far terrain, isn't limited.

**Notifications** tell you when a flight lands, stops, evacuates, starts or ends a pitstop, starts or ends a hold, calls off a landing, or has an emergency. Stopping a flight yourself sends none. With them on, Minecraft stays in the background when a flight ends, and comes to the front by itself only if the flight stops in the air and you have to take control. Turning them on sends a test notification; if you don't see it, allow notifications in your system settings (on a Mac they come from Script Editor). Windows can hold notifications back while you play in full screen. On Linux they need `notify-send`.

### 📒 Flight log

**More → Flight log** in the cruise panel shows your totals and past flights. The log is kept on your computer only, in `config/elytra-cruise-flight-log.csv`, which opens in any spreadsheet; it includes the server or world each flight was in. Bailout tests and takeoffs that never left the ground aren't logged.

### 🆘 Evacuation

| Trigger | Action |
|:---:|---|
| `/elyevac` | Evacuate now (also takes over a cruise in progress) |
| `/elyevac stop` or <kbd>Q</kbd> | Cancel |
| **EVACUATE** button | Same, from the cruise panel |
| Evacuate key | Unbound by default — set it in Controls → Elytra Cruise |

Evacuation aims away from every player not on your friends list (and from dangerous mobs and explosives), jumps and opens the elytra, and climbs to Y 320 (Y 118 in the Nether). Every tick it forecasts two seconds of flight and picks the path closest to "away and up" that touches nothing, keeping a margin around blocks and a wider one around end crystals, respawn anchors and TNT. It swaps an elytra on from your inventory if you're wearing a chestplate, refills rockets from your inventory, reopens the glide if it's knocked out, and ignores the durability floor that normally forces a landing.

Once it's 400+ blocks from where it started, with no enemy within 160 blocks, it hands over to the normal landing (pad search, threat checks, retreats). If that landing fails while you're still in the air, it evacuates another 250 blocks and tries again. It ends only when you cancel it, after you land, or if it runs out of rockets on the ground. Under the Nether roof it follows the caves like Nether mode, also with the mode off, and lands there. On top of the roof it doesn't land on its own.

## 📦 Installation

1. Install [Fabric Loader](https://fabricmc.net/use/) 0.16.0+ and [Fabric API](https://modrinth.com/mod/fabric-api).
2. Install [Xaero's World Map](https://modrinth.com/mod/xaeros-world-map) (Xaero's Minimap is optional).
3. Download the jar matching your Minecraft version from [Releases](https://github.com/BrokenLatchhook/elytramod/releases) and drop it in `mods/`.

| Minecraft | Java |
|:---:|:---:|
| 1.21.4 | 21+ |
| 26.2 / 26.3 | 25+ |

## ⚠️ Notes

Landing and evacuation checks were tested with offline simulations, not live servers (evacuation: `source/tests/evac-sim-1.0.24.log`). Holding, resuming, Eco mode, the flight log and what notifications say were also tested in a singleplayer world on 1.21.4, 26.2 and 26.3, but not on a live server. Showing notifications was tried on a Mac only.

Nether mode was flown in a simulator with the game's elytra physics, through 20 naturally generated Nethers with random seeds (`source/tests/CaveTest.java`), also with lag, late rockets, slow chunks and knocks. Of 771 flights on a nearly final version, 730 landed, 40 didn't take off or gave up without harm, and one ended in lava; its cause is fixed. If rockets stop working altogether in mid-air, about one flight in four ends in lava. In the real game, earlier builds made 36 flights in six of those worlds without a death, and its features were tried in singleplayer on 1.21.4, 26.2 and 26.3. The last fixes haven't been flown in the real game. It has not been tested on a live server or in a fight, and mobs aren't dodged.

A route can still fail because of speed, lag, unloaded chunks or moving mobs — stay at the controls, especially when landing in water.

## 🔌 API for other mods

Since 1.0.25, other client mods can start, stop and watch flights and change settings through `cruise.api.CruiseApi`. It uses no Minecraft types, so the same code works on 1.21.4, 26.2 and 26.3. Compile against the Elytra Cruise jar (e.g. `modCompileOnly files("libs/elytra-cruise-1.0.25-1.21.4.jar")`) and check the mod is there before touching the class:

```java
import cruise.api.CruiseApi;

if (FabricLoader.getInstance().isModLoaded("cruise") && CruiseApi.isAvailable()) {
    CruiseApi.Result r = CruiseApi.startCruise(1200, -350);
    if (!r.ok()) player.sendMessage(Text.literal("Cruise refused: " + r.message()), false);
}
```

Call it on the client thread (tick events, client commands, screens, `MinecraftClient.execute`); other threads get an `IllegalStateException`.

| Area | Methods |
|---|---|
| Actions | `startCruise(x, z)`, `flyRoute(List<Waypoint>)`, `resumeRoute()`, `startHold(x, z)`, `holdHere()`, `continueFlight()`, `endHold()`, `startAirshow()`, `endAirshow()`, `evacuate()`, `stop(note)` (each returns a `Result` with `ok()` and `message()`) |
| State | `isActive()`, `mode()` (`IDLE`, `CRUISE`, `ROUTE`, `HOLD`, `AIRSHOW`, `EVACUATION`, `PITSTOP`), `stage()` (`NETHER` under the Nether roof), `status()`, `destination()`, `route()`, `routeLeg()`, `canResumeRoute()` |
| Events | `addListener(Listener)` / `removeListener` with `started(Mode)` and `stopped(String reason)` |
| Flight settings (saved, except `rocketShop` and `debugOverlay`) | `cruiseAltitude` (100–700), `riptide`, `turbo`, `humanize`, `restockAt` (1–999), `holdRadius` (48–200), `rocketShop`, `debugOverlay`; altitude and Riptide can't change mid-flight |
| Friends (saved) | `friends`, `setFriends`, `addFriend`, `removeFriend`, `playerRetreat`, `disconnectAfterFailedLandings` |
| Pitstops (saved) | `pitstopDurability` (60–300), `pitstopHunger` (0–14), `pitstopShop`, `pitstopBuyFood`, `pitstopBuyRockets`, `pitstopResume` |

Actions refuse with a message (not in a world, already flying, not enough rockets, no clear launch…) rather than throwing; out-of-range arguments throw `IllegalArgumentException`. `evacuate()` takes over a running flight, like `/elyevac`. Under the Nether roof, flights are refused until the player has switched Nether mode on and confirmed its warning. Resuming, holding and `Mode.HOLD` need 1.0.26 (`CruiseApi.API_VERSION` 2).

## 🛠️ Building

`build/build-1.21.4.sh` builds the 1.21.4 jar from `source/` using a Prism Launcher Fabric 1.21.4 instance. `source/scripts/modern.sh` ports and builds the 26.x versions.

---

<div align="center">

Made by **BrokenLatchhook** · [broken@socialtap.social](mailto:broken@socialtap.social)

All rights reserved — see [LICENSE.md](LICENSE.md).

</div>
