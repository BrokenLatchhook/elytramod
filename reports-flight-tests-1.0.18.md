# Elytra Cruise 1.0.18

## Controls

Press Q to open the panel. The Cruise Y slider covers 100–700 with a default of Y 320. The slider snaps near 320. Lower settings check loaded terrain before turning. Complicated paths, poor visibility into unloaded chunks, Riptide and shop stops can trigger a high climb. The selected slider value applies again on the next flight. Landing can require extra altitude for the dive and flare.

Choose Fly plans with Xaero’s World Map installed. Pan and zoom as usual in your current dimension. Tap 1 to add a point or hold 1 and move the pointer to draw at 48-block intervals. The first point is the start and the last is the landing destination. The mod flies to the start automatically. Press 2 to undo, 3 to clear, 4 to save, 5 repeatedly to cycle through saved plans, or 6 to fly. Plans enable takeoff and landing. Disable bailout testing before starting a plan.

Plans are stored under config/elytra-cruise-plans by dimension. Different worlds sharing a dimension can see the same plans. Check the coordinates before flying. Debug shows an overhead plot of the current search. Red indicates rejected or scanned positions, green indicates feasible options, blue shows trajectory predictions, gold marks a target, and white marks the player. Overlapping paths share pixels. The overlay refreshes when the planner searches again.

The emergency landing threshold is 40 durability during active flight. At or below that threshold a new launch is blocked. A missing or unusable elytra, manual interruption, unloaded terrain, lack of a safe site or exhaustion of retries can still require manual control. Stay present, particularly if landing in water.

## Los Perrito terrain checks

I read the saved Overworld region files without modifying them. The sweep centered on saved spawn X −753, Z −238, used a horizontal radius of 5,000 blocks and read 231 region files. Each modeled column used its top surface, with vegetation and thin coverings simplified. The offline block classification approximates Minecraft collision shapes. Some partial blocks were excluded conservatively. Water sites required a 3 × 3 patch of still water at least two blocks deep. Dry land gets priority in the local search.

| Result | Columns |
|---|---:|
| A modeled site within 32 blocks | 50,794,825 |
| A site found by the extended search | 196,051 |
| No modeled alternative after widening the search | 0 |
| Total modeled | 50,990,876 |
| No saved or usable surface data | 27,548,801 |

The simulation cached a glide from 180 blocks above the target, 32 blocks away, traveling at 1.5 blocks per tick. It checked the swept footprint at six samples per tick and compared the resulting 214-cell clearance profile with the terrain in up to four orientations. The extended search samples square rings out to 159 blocks on each axis. Wider searches require the server to supply the chunks. The first pass with water enabled and a 96-block search limit left 24,765 unresolved columns.

The sweep tests for the existence of a plausible approach. It does not fly a separate live client to each block or execute the entire bailout sequence at each location. A site can still fail in game. Changes in starting velocity, collisions, threats, durability, latency, loading distance and player input matter. The three builds were compiled and checked offline. Minecraft and the Xaero UI were not exercised in a live session.

## Additional checks

The flight model tested 960 flat approaches across five heights from 180 to 330 blocks. Shorter approaches produced misses, so routine landings still reserve 180 blocks of clearance. The low-route checks use a fixed-height steering simulation. A climb result means the planner requested the high-altitude fallback. It does not verify completion of the climb. The separate climb probe uses approximate acceleration over saved voxel data and includes deliberately obstructed launch points. A planned ramp can still fail to clear an overhang.

| Y 200 route scenarios | Stayed low | Requested climb | Modeled collision | Stalled |
|---|---:|---:|---:|---:|
| Los Perrito | 16,757 | 8,819 | 0 | 0 |
| Synthetic obstacles | 3,689 | 1,711 | 0 | 0 |

The first route run had 16 stalls. A sustained turn away from the destination now requests a climb. In the separate climb probe near X −903, Z −308, the planner found 231 ramps among 683 obstructed starts. The simplified flight model exited 118 of those ramps. Takeoff under overhangs remains experimental. These figures do not imply that every flight will complete.

At Y 100, the fixed-height Los Perrito probe completed 9,493 routes at low altitude and requested 13,995 climbs. It recorded no collisions or stalls before handoff. At 636 blocks of descent, 21 of 24 tests met the strict half-block target. All 24 met the safe-neighbor criterion on a simulated flat surface. A tower without adjacent support still requires a precise landing or another approach.
