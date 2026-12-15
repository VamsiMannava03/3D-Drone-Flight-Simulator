# 3D-Drone-Flight-Simulator

Hover is a Java desktop app that simulates drones flying in a 3D world under real physics. Users add drones, plan missions such as take off, fly to a point, hover and land, and watch the results in 2D and 3D views. The simulation models gravity, thrust, drag, wind, battery drain and collisions, so students can test drone behaviour without the cost and risk of a real drone. It is built with MVC and a custom physics engine so new drone types and features can be added without rewriting the system.

## Team

Vamsi Mannava @VamsiMannava03

Muhammed Bilal @Attested-paper51

Taha Oguzhan Ucar @ozi14

Sophakotra Son @Ulton321

## Setup and Run

### What you need

- **JDK 25.** Install a JDK 25 build, for example
  [Eclipse Temurin 25](https://adoptium.net/temurin/releases/?version=25), and make sure
  `java -version` prints 25. If the build says `release version 25 not supported`, your
  `JAVA_HOME` still points at an older JDK: set it to the JDK 25 folder and open a new terminal.
- **Nothing else.** Maven and JavaFX are downloaded automatically by the Maven Wrapper
  (`mvnw`) on the first run, so the first build takes a minute or two.

### Clone and run

```bash
git clone https://github.com/VamsiMannava03/3D-Drone-Flight-Simulator.git
cd 3D-Drone-Flight-Simulator
./mvnw javafx:run      # open the Hover window
```

On Windows, use `mvnw.cmd` in place of `./mvnw` (for example `.\mvnw.cmd javafx:run` in
PowerShell). On macOS or Linux, if the shell says permission denied, run `chmod +x mvnw` once.

### More commands

```bash
./mvnw verify          # compile, run all JUnit tests and check coverage
./mvnw javafx:run      # open the Hover window (3D view, top and side views)
./mvnw javafx:run -Djavafx.args=--demo=2             # start on demonstration 2 (Delivery)
./mvnw javafx:run "-Djavafx.args=--demo=2 --parcel=1.5"  # a parcel too heavy: left at the shop
./mvnw javafx:run -Djavafx.args=text                 # the town demo in the console
./mvnw javafx:run "-Djavafx.args=text --demo=2"      # a demonstration in the console
./mvnw javafx:run -Djavafx.args=--seed=7             # the town with another gust pattern
./mvnw javafx:run "-Djavafx.args=--report-at=40"       # show the outcome card after 40 s
./mvnw javafx:run "-Djavafx.args=--screenshot=shots/hover.png --screenshot-at=6"
```

On Windows use `mvnw.cmd` in place of `./mvnw`; in PowerShell keep the quotes around
`"-Djavafx.args=..."`. `--wind=S` sets the steady wind in m/s (0 to 12), `--wind-from=W`
where it blows from (`north`, `north-east`, ... `north-west`; wind is named after where it
comes from, so `west` blows east) and `--gusts=G` the gusts (`none`, `light`, `moderate`,
`strong`), `--return-home=on` or `off` switches sending drones home on low battery (each
demonstration has its own setting otherwise), `--parcel=KG` weighs the delivery's parcel (0.01
to 3 kg; the quadcopter takes at most 0.95 kg), for example `"-Djavafx.args=text --demo=2 --wind=5 --wind-from=west --gusts=light"`.

### Demonstrations

The window opens on an **empty world**, only the ground, as the SRS use case starts: add a
drone, set the wind and give it a mission, guided by the steps on the side. Or pick a preset
**demonstration**. Each one shows its purpose, a list of steps
that tick off live as the simulation reaches them, and the expected outcome; "try this" steps
suggest what to change next. Pick another from the drop-down at the top of the side panel, then
adjust the wind and seed (the same demonstration starts again with them), add or remove drones,
or give any drone a mission.

| # | Demonstration | What it shows |
|---|---|---|
| 1 | Take-off and landing | Two drones fly a full mission and land back on their pads |
| 2 | Delivery: shop to house | The SRS use case as an errand: a quadcopter flies from its depot to the Corner Shop, lands on the shop's pad and loads a 0.5 kg parcel, flies it through a 5 m/s wind to Elm St 1's front door, drops it (the drone gets lighter, the parcel stays on the doorstep) and hovers; during the hover its battery runs low and it cuts the hover short and flies home to its depot at the end of Elm Street (FR8, FR16). The Adjust card weighs the parcel: heavier drains the battery sooner (at 0.7 kg it runs flat on the way home), and one too heavy to fly with (over 80 % of the thrust just to hover) is refused at the shop. Wind costs battery too: up to Strong (8 m/s) the delivery still makes it, but in a Storm the drone turns home before the door and falls short |
| 3 | Wind and repeatability | Four drones fly patrol loops in seeded gusts; the same seed gives the same flight |
| 4 | Collisions | A drone into a tower and two head-on: every contact is a crash (FR13) |
| 5 | Battery | Two drones fly laps of a tour round the town. b1 set off half charged: far out on its second lap it warns at 20 %, the return-home policy calls it back, and it lands on its pad on its reserve while b2 flies on (FR7). With return home off it flies on until its battery runs flat, and falls |
| 6 | No-fly zone | One drone flies round the hospital zone, one over its ceiling; neither enters (FR14) |
| 7 | Free flight | The town below, to try anything |
| 8 | Empty world: the use case | Only the ground: add a drone with a payload, set the wind, build the mission and fly it, as in the SRS use case (the window opens here) |

The town demo flies four quadcopters with the team's hover and waypoint controllers over a small
town in seeded gusty wind, and a fixed-wing plane that is launched from a field south-west of
the town, flies a mission west of it and lands; the same seed and wind always give the same
flight. All five reach their targets; to see a crash, select a drone and double-click the
ground beyond a tower, so it flies through the tower at its height. A plane sent somewhere
circles the point, no lower than 15 m; a plane that is landing cannot be sent. The console mode prints the events as they happen and ends with the flight report.

### The window

The window has a cartoon block-game look. The 3D world is built from blocks: stepped ground
with grass tops and earth sides, block water, cube trees, stair-step roofs, towers with rows of
lit windows, blocky clouds and blocky drones. Each drone leaves a see-through ribbon
that tapers off behind it, and each target is an open block frame over a dotted column. Gusts of wind
are drawn like a wind icon: a line that ends in a curl, with short dashes beside it. They point
the way the wind blows, grow longer in a stronger wind, roll their curl up as they appear and
unroll it as they fade, and bob as they drift; they move with simulated time, so they stop when
paused. The top and side views show the wind of the
moment in their header, with an arrow whose dashes flow with it. Far hills fade into a stepped haze under a soft blue sky.
The 3D view is drawn at full resolution with smoothed edges, so the details stay clear; press
**P** for a retro look, drawn at half the resolution and enlarged with hard edges under a
dithered sky. The panels use square corners, hard shadows, a small retro palette and two
bundled pixel fonts, Silkscreen and VT323 (both under the SIL Open Font License, see
`src/main/resources/dronesimulation/view/fx/fonts/`).

- **Top bar:** pause or resume, one 0.01 s step, run again (from the start, with your missions
  and orders, so it plays exactly the same), speed from 1/4x to 8x,
  **Report**, **?** for help, a LIVE or PAUSED chip and the clock.
- **3D view or Top and side views**, switched at the top left. Click a drone to select it,
  double-click it to follow it, and double-click the ground to send the selected drone there
  at its height. A drone on a mission takes it as a detour: it flies to the point, then goes
  back to its mission at the step it was on. Drag to turn, right-drag to move and scroll to zoom the 3D camera.
  The camera glides rather than jumps: following, it trails softly a little ahead of the drone;
  a demonstration with one drone (like the delivery) follows it from the start; and when
  something loud happens it swings to that drone (unless you moved the camera in the last few
  seconds). A drone low on battery wears a pulsing amber ring and a "LOW BATTERY 17 %" tag;
  one the return-home policy sent home wears a blue ring and tag, with a dashed line to its
  home pad. A dropped parcel sends a ripple out where it lands. The selected drone has a violet
  arrow blowing at it from upwind, as long as the wind there is strong. Its yellow thrust arrow
  and the model lean into the wind: the flight controller cancels the drift, so the path stays
  straight, but the lean, throttle and battery show what holding it costs.
- **Side panel:** the **Demonstration** card (purpose, live steps and expected outcome), the
  **Adjust** card (five wind speeds from calm to storm, the direction the wind comes from, the
  gusts from none to strong, the seed with a dice button, which only matters when there are
  gusts, and a return-home-on-low-battery switch; changing them starts the demonstration again), a live card per drone (state, height, speed, distance to
  go, mass, current mission step, its specifications (max thrust, battery capacity and the
  throttle it needs to hover, which falls when it drops a payload), throttle and battery, and the wind where it flies (for example "wind 8.0 m/s from N · crosswind · leans 17°");
  click to select, double-click to follow),
  the **Fleet** controls (add a quadcopter or hexacopter where you say, with an optional payload
  and its own mass, max thrust and battery capacity, or the type's when left empty; a drone too
  heavy for its thrust is refused,
  or remove the selected drone; the run starts again with the new drones), the **Mission**
  editor (it says whether the selected drone is in the air or on the ground, flags the steps it
  cannot fly, and saves, loads and flies a mission), a telemetry chart of the last 30 s and the
  time-stamped event log (click an event to select its drone).
- **Timeline** along the bottom: a mark for every event; click or drag to jump to any moment.
  Jumping back replays the run with the orders you gave, so it is the same flight.
- **Banner and toasts:** the moments that matter (the parcel dropped or refused, low battery,
  return home, a flat battery, a crash, entering a no-fly zone) get a large banner across the
  top of the view and a strong toast that stays 6 s; routine moments (take-off, landing, pickup,
  mission complete) get a quiet toast; the rest only go to the log. A drone's card turns the
  colour of its state, with a strip naming it and a larger battery figure. Hitting a building or another
  drone is a crash (found by the `CollisionDetector`), and the wreck falls to the ground,
  carried by the wind. The log and toasts show the simulation's own events, as the drones,
  missions and collision detector publish them.
- **Outcome card:** when the demonstration reaches its outcome (every step it can check has
  ticked), when every drone has come down, or after 120 s (`--report-at=S`), the run
  pauses and shows a verdict, **MISSION SUCCESS** or **MISSION FAILED** with the first goal
  missed (**RUN OVER** for a free flight with no goal), every goal of the demonstration ticked
  or crossed, targets reached, crashes, distance flown and flight time, each drone's outcome,
  and a row per drone with its parcel (delivered, refused or still aboard), whether it was sent
  home, its battery, whether it crashed and how often it entered a no-fly zone, with **Replay**.

| Keys | |
|---|---|
| Space, S, R | pause or resume, one step, run again with your orders |
| + and - | faster or slower |
| Left and Right (Shift: 10 s), Home, End | move along the timeline |
| 1 to 9, Tab | select a drone |
| F, O, V | follow the selected drone, overview, switch 3D and 2D |
| P | retro big pixels in the 3D view on or off |
| H, Esc | help; close a card or clear the selection |

## Architecture and Design

Hover follows strict **Model-View-Controller**. The model has no UI code; views only read
snapshots (`WorldSnapshot`, `DroneSnapshot`) and never change the model.

Each simulation step is 0.01 s: missions run, flight controllers decide each drone's throttle and
thrust direction, the drones update (battery drain), the physics engine moves every body, the
`CollisionDetector` crashes anything that touched, and then the `EventBus` delivers the step's
events to every listener at once.

| Pattern | Where |
|---|---|
| Strategy | Flight controllers (`FlightController`), forces (`Force`), wind (`WindField`), air density (`Atmosphere`) |
| State | Drone lifecycle: idle, taking off, flying, landing, landed, crashed |
| Command | Mission steps (take off, go to, hover, drop payload, land), run by `MissionRunner` |
| Observer | `EventBus` delivers `SimulationEvent`s to every `SimulationListener` (event log, policies) |
| Template Method | `AbstractDrone.ownForces()` calls `extraForces()`, which drone types override |
| Builder | `DroneBuilder` |
| Decorator | `NoisySensor` and `BiasedSensor` wrap a sensor; `GroundContactEngine` wraps the physics engine; `FleetEdits.apply` and `ReturnHome.set` wrap a scenario factory with the user's drones and return-home setting |
| Facade | `HoverFacade`, the one entry point the window uses |
| Null Object | `NullDrone`, `NullFlightController`, `NullMissionStep`, `NullEventPublisher`, `NullSimulationListener`, `NoWind` |

UML class, state and sequence diagrams (Mermaid) are in [`docs/uml/`](docs/uml/README.md). Who
owns which part is in [`docs/team.md`](docs/team.md).

## Project Structure

| Path | Description |
|------|-------------|
| `src/main/java/dronesimulation/Main.java` | Entry point: opens the window, or the console mode with `text` |
| `model/` | Model: all simulation state and logic, no UI code. `Vector3D` is the immutable vector used everywhere |
| `model/physics/` | `PhysicsEngine` and `OwnPhysicsEngine` (semi-implicit Euler), gravity, drag, air density by altitude, seeded gusty wind, ground contact, the clock |
| `model/drones/` | `Drone`, `AbstractDrone`, `Quadcopter`, `Hexacopter`, `FixedWing`, lifecycle states, `Battery`, `Payload`, `DroneBuilder`; `sensors/` holds the sensor decorators |
| `model/control/` | Flight controllers: hover, altitude hold, waypoint, return to home, fixed-wing flight and landing |
| `model/missions/` | Mission steps, `MissionPlan`, `MissionRunner`, `MissionValidator`, `MissionFile` (save and load) |
| `model/events/` | `SimulationEvent`, `SimulationEventType`, `SimulationListener`, `EventBus` |
| `model/obstacles/` | Buildings, boxes and spheres that drones can hit |
| `model/world/` | `CollisionDetector`, `NoFlyZone` and `NoFlyZoneMonitor`, `ReturnHomePolicy` |
| `model/engine/` | `SimulationEngine` (fixed-step loop, pause, speed, reset, seek), scenarios, snapshots, the flight recorder and report |
| `controller/` | `HoverFacade` and the demo scenario |
| `view/` | `fx/` the JavaFX window and panels, `scene/` the 3D world, `panel/` plain-Java panel logic, `TextView` the console mode |
| `src/test/java/` | JUnit 5 tests, mirroring the main package layout |
| `docs/` | UML diagrams and the team split |
| `.claude/docs/` | The Software Requirements Specification (PDF and text) |
| `.github/` | CI workflow, code owners and the pull request template |

## Requirements Status

| SRS requirement | Status | Notes |
|---|---|---|
| FR1: Drone types with configurable mass, thrust, drag, battery, position | Complete | Quadcopter, hexacopter and fixed-wing through `DroneBuilder`; mass, max thrust, battery and payload set in the Fleet card |
| FR2: Fixed 0.01 s steps, independent of frame rate | Complete | `SimulationEngine.advance` turns real time into whole steps |
| FR3: Gravity, thrust and air drag | Complete | Accuracy tests for free fall, hover drift and terminal velocity |
| FR4: Air density falls with altitude | Complete | `StandardAtmosphere` with `AtmosphericDrag` |
| FR5: Wind with seeded gusts | Complete | Wind speed, direction, gusts and seed in the window and with `--wind`, `--wind-from`, `--gusts`, `--seed` |
| FR6: Land at 3 m/s or less, crash above | Complete | `GroundContactEngine` reports the touchdown speed |
| FR7: Battery drain by throttle, no thrust when empty | Complete | Low battery reported below 20%, again at each take-off below it |
| FR8: Payloads change the mass | Complete | Delivery demonstration: the parcel is loaded at the shop by `PickUpPayloadStep` (refused if too heavy) and dropped at the house; any added drone can carry a payload, and its card shows the mass and the parcel |
| FR9: Hover, altitude hold, waypoint, return home, fixed-wing controllers | Complete | |
| FR10: Missions as steps, saved and loaded from files | Complete | The mission editor in the side panel builds, saves, loads and flies a mission |
| FR11: Mission validation, such as no hovering for a plane | Complete | `MissionValidator`; the editor marks steps the selected drone cannot fly |
| FR12: Lifecycle states that block illegal actions | Complete | State pattern |
| FR13: Collisions are crashes | Complete | Drone-obstacle and drone-drone, wired into the engine |
| FR14: No-fly zone entry and exit | Complete | `NoFlyZoneMonitor` runs each step; the hospital zone in every demonstration |
| FR15: Events to every listener, once, in a fixed order | Complete | `EventBus`, delivered at the end of each step |
| FR16: Automatic return home on low battery | Complete | A scenario switches on `ReturnHomePolicy` with its safe height; the engine watches every drone on a mission, the user's too; the user switches it on or off in the Adjust card or with `--return-home` |
| FR17: 2D and 3D views, drone status, event log | Complete | 3D, top and side views, drone cards, telemetry, event log, timeline |
| FR18: Start, pause, reset, speed | Complete | Plus one-step and timeline seek |
| FR19: Same scenario, same result | Complete | Determinism tests on the engine, demo, controllers and sensors |

Not delivered: the stretch goals (RK4, ode4j adapter, jMonkeyEngine view). Drones are added
and removed between runs: the run starts again with the new set, so it stays repeatable.

## Testing

- **1270 JUnit 5 tests**, all passing, run with `./mvnw verify`.
- **Mutation testing (PIT):** `./mvnw -Pmutation test-compile org.pitest:pitest-maven:mutationCoverage`
  changes one line of the model, controller and panel code at a time (a comparison, a return
  value, a calculation) and checks that a test fails; the report is in `target/pit-reports/`.
  It is not part of `verify`, as a full run takes several minutes.
- **Coverage (JaCoCo):** 99.8% of lines and 99.3% of branches in the model. The build fails
  below 80% line coverage; JavaFX classes are left out of the gate since they need a screen.
- **CI:** GitHub Actions builds and tests every pull request on macOS and Windows.
- **Accuracy tests** check the physics against known formulas (free fall, hover drift, terminal
  velocity), and full-flight tests fly drones through real physics (take-off, waypoints, return
  home, fixed-wing landing).
- **Reviews:** every pull request needed two approvals. Reviewers ran mutation checks and
  edge cases, and each finding got a test.
- **Limitations:** collisions are only checked at the end of each step (fine at our speeds);
  fixed-wing missions are only reliable in light wind; and the views are tested by hand, not by
  automated UI tests.

## Team Contributions

| Member | Contributions | Merged PRs |
|--------|---------------|------------|
| Vamsi Mannava (@VamsiMannava03) | Repo setup, Maven layout and Wrapper, CI on macOS and Windows with the JaCoCo gate; `Vector3D`; drone interfaces, quadcopter, hexacopter and fixed-wing, lifecycle states, battery, payloads, `DroneBuilder`, sensors; drone and mission events; mission steps, validation and mission files; the mission editor | #1, #2, #3, #16, #17, #18, #19, #20, #24, #25, #26, #34, #35, #39, #43, #49, #50, #55 |
| Muhammed Bilal (@Attested-paper51) | Obstacles; the event system (`SimulationEvent`, `SimulationListener`, `EventBus` with end-of-step delivery and listener isolation); `CollisionDetector` (FR13); no-fly zones (FR14); `ReturnHomePolicy` (FR16); UML diagrams; README and final slides | #4, #36, #38, #40, #44, #47, #48 |
| Sophakotra Son (@Ulton321) | Simulation engine (fixed-step loop, pause, speed, reset, seek, snapshots, return home and no-fly zones wired in); the JavaFX window: 3D world, top and side views, drone cards, telemetry, event log, timeline, outcome card, block look; demonstrations with live steps, fleet controls; `HoverFacade`, demo scenario, console mode | #31, #32, #42, #51, #57, #60 |
| Taha Oguzhan Ucar (@ozi14) | Physics engine with accuracy tests, atmospheric drag, air density, seeded gusty wind, ground contact, the clock; flight controllers (hover, altitude hold, waypoint, return to home, fixed-wing flight and landing); sensors in the controllers | #5, #21, #22, #23, #28, #29, #30, #33, #37, #45, #46, #53, #54 |



