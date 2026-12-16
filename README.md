# Hover: 3D Drone Flight Simulator

[![CI](https://github.com/VamsiMannava03/3D-Drone-Flight-Simulator/actions/workflows/ci.yml/badge.svg)](https://github.com/VamsiMannava03/3D-Drone-Flight-Simulator/actions/workflows/ci.yml)
![Java 25](https://img.shields.io/badge/Java-25-orange)
![JavaFX 25](https://img.shields.io/badge/JavaFX-25-blue)
![Tests](https://img.shields.io/badge/tests-1381%20passing-brightgreen)
![Coverage](https://img.shields.io/badge/model%20coverage-99.9%25-brightgreen)

Hover is a Java desktop app that simulates drones flying in a 3D world under real physics. Users
add drones, plan missions such as take off, fly to a point, hover and land, and watch the results
in 2D and 3D views. The simulation models gravity, thrust, drag, wind, battery drain and
collisions, so students can test drone behaviour without the cost and risk of a real drone. It is
built with MVC and a custom physics engine, so new drone types and features can be added without
rewriting the system.

![A quadcopter carries a parcel from the Corner Shop to Elm St 1 through a 5 m/s wind](docs/images/delivery.png)

*Demonstration 2: a quadcopter carries a parcel from the Corner Shop to a house through a
5 m/s wind; the camera follows it, the yellow arrow is its thrust and the violet arrow the wind.*

## Contents

- [Highlights](#highlights)
- [Team](#team)
- [Setup and run](#setup-and-run)
- [Demonstrations](#demonstrations)
- [The window](#the-window)
- [Architecture and design](#architecture-and-design)
- [Project structure](#project-structure)
- [Requirements status](#requirements-status)
- [Testing](#testing)
- [Team contributions](#team-contributions)

## Highlights

- **Real physics, our own engine:** gravity, thrust, air drag with density falling with altitude,
  seeded gusty wind and ground contact, integrated with semi-implicit Euler at a fixed 0.01 s
  step behind a `PhysicsEngine` interface.
- **Three kinds of drone:** quadcopter, hexacopter and fixed-wing plane, each with its own flight
  controllers (hover, altitude hold, waypoint, return to home, fixed-wing flight and landing).
- **Missions:** take off, go to, hover, pick up and drop a parcel, land; checked before they fly,
  saved to and loaded from files.
- **A living world:** collisions are crashes, no-fly zones are watched, and a drone low on
  battery is called home on its own.
- **Repeatable:** the same scenario and seed always give the same flight, so a run can be
  replayed or scrubbed back and forth on the timeline exactly.
- **Easy to watch:** eight guided demonstrations whose steps tick off live, a banner for the
  moments that matter, a camera that follows the action and a report card with a verdict.

## Team

Vamsi Mannava @VamsiMannava03

Muhammed Bilal @Attested-paper51

Taha Oguzhan Ucar @ozi14

Sophakotra Son @Ulton321

## Setup and run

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

## Demonstrations

The window opens on an **empty world**, only the ground, as the SRS use case starts: add a
drone, set the wind and give it a mission, guided by the steps on the side. Or pick a preset
**demonstration** from the drop-down at the top of the side panel. Each one shows its purpose,
a list of steps that tick off live as the simulation reaches them, and the expected outcome;
"try this" steps suggest what to change next. Changing the wind, seed, parcel or drones starts
the same demonstration again with them.

| # | Demonstration | What it shows |
|---|---|---|
| 1 | Take-off and landing | Two drones fly a full mission and land back on their pads |
| 2 | Delivery: shop to house | The SRS use case as an errand: a quadcopter flies from its depot to the Corner Shop, loads a 0.5 kg parcel, flies it through a 5 m/s wind to Elm St 1's front door and drops it; hovering there, its battery runs low and it flies home (FR8, FR16). A heavier parcel drains the battery sooner (0.7 kg runs flat on the way home); one too heavy to fly with is refused at the shop; in a storm the drone turns back before the door |
| 3 | Wind and repeatability | Four drones fly patrol loops in seeded gusts; the same seed gives the same flight |
| 4 | Collisions | A drone into a tower and two head-on: every contact is a crash (FR13) |
| 5 | Battery | Two drones lap the town. b1 set off half charged: far out on its second lap it warns at 20 %, the return-home policy calls it back and it lands on its reserve while b2 flies on (FR7, FR16). With return home off it runs flat and falls |
| 6 | No-fly zone | One drone flies round the hospital zone, one over its ceiling; neither enters (FR14). Send a drone across the zone and it plans its own way round, the shorter side; a point inside the zone is refused |
| 7 | Free flight | The town below, to try anything |
| 8 | Empty world: the use case | Only the ground: add a drone with a payload, set the wind, build the mission and fly it, as in the SRS use case (the window opens here) |

| | |
|---|---|
| ![Delivery: the drone turns home on low battery after dropping the parcel](docs/images/low-battery.png) | ![Battery: b1 is called home from far out on its tour](docs/images/battery-tour.png) |
| **2. Delivery:** the parcel is on the doorstep, the battery falls below 20 % and the drone is sent home, with a ring, a tag and a dashed line to its pad | **5. Battery:** b1, sent out half charged, turns home mid-tour while b2 keeps flying its loop |
| ![Wind: four drones fly patrol loops in seeded gusts](docs/images/wind.png) | ![Collisions: two drones meet head-on and one flies into a tower](docs/images/collisions.png) |
| **3. Wind and repeatability:** gusts drawn like a wind icon push four drones off their loops; the controllers steer back | **4. Collisions:** every contact is a crash, told by a banner and a toast with what it hit |
| ![No-fly zone: one drone flies round the hospital zone, one above it](docs/images/no-fly-zone.png) | ![The report card after the delivery](docs/images/report.png) |
| **6. No-fly zone:** z1 swings round the red hospital column, z2 crosses above its ceiling | **The report:** a verdict, every goal ticked, and per drone its parcel, battery, crashes and no-fly entries |

The console mode (`text`) flies the same demonstrations without a window, printing the events as
they happen and ending with the flight report. A plane sent somewhere circles the point, no
lower than 15 m; a plane that is landing cannot be sent.

## The window

The window has a cartoon block-game look: stepped ground, block water, cube trees, stair-step
roofs, towers with rows of lit windows and blocky drones, each leaving a see-through ribbon.
Gusts are drawn like a wind icon, a line ending in a curl, pointing the way the wind blows and
longer when it is stronger. Press **P** for a retro look with big pixels. The panels use two
bundled pixel fonts, Silkscreen and VT323 (both under the SIL Open Font License, see
`src/main/resources/dronesimulation/view/fx/fonts/`).

![Top and side views of the wind demonstration](docs/images/top-and-side.png)

*The top and side views: the town, the hospital's no-fly zone, each drone's track and the wind
of the moment in the header.*

- **Top bar:** pause or resume, one 0.01 s step, run again (with your missions and orders, so it
  plays exactly the same), speed from 1/4x to 8x, **Report**, **?** for help, a LIVE or PAUSED
  chip and the clock.
- **3D view or top and side views**, switched at the top left. Click a drone to select it,
  double-click it to follow it, and double-click the ground to send the selected drone there
  (a drone on a mission takes it as a detour and then carries on). If the straight way crosses
  a no-fly zone below its ceiling, the drone flies round it, 6 m outside its edge and the shorter
  way; mission go-to steps are routed the same way, and a point inside a zone is refused. Drag to turn, right-drag to
  move and scroll to zoom.
- **Camera:** it glides rather than jumps. Following, it trails softly a little ahead of the
  drone; a demonstration with one drone follows it from the start; when something important
  happens it swings to that drone, unless you moved the camera in the last few seconds.
- **On the drones:** a drone low on battery wears a pulsing amber ring and a "LOW BATTERY 17 %"
  tag; one sent home wears a blue ring and tag with a dashed line to its pad; a dropped parcel
  sends a ripple out where it lands. The selected drone has a violet arrow blowing at it from
  upwind; its yellow thrust arrow and the model lean into the wind. The controller cancels the
  drift, so the path stays straight, but the lean, throttle and battery show what it costs.
- **Side panel:** the **Demonstration** card (purpose, live steps, expected outcome); the
  **Adjust** card (wind from calm to storm, where it comes from, gusts, the seed, the parcel's
  weight and the return-home switch); a live card per drone (state, height, speed, distance to
  go, mass and parcel, mission step, specifications, the wind where it flies such as "wind
  8.0 m/s from N · crosswind · leans 17°", throttle and battery); the **Fleet** controls (add a
  quadcopter or hexacopter with its own mass, thrust, battery and payload, or remove one); the
  **Mission** editor (flags steps the drone cannot fly, saves, loads and flies a mission); a
  telemetry chart of the last 30 s; and the time-stamped event log.
- **Timeline** along the bottom: a mark for every event; click or drag to jump to any moment.
  Jumping back replays the run with the orders you gave, so it is the same flight.
- **Banner and toasts:** the moments that matter (a parcel dropped or refused, low battery,
  return home, a flat battery, a crash, entering a no-fly zone) get a large banner and a strong
  toast; routine moments get a quiet toast; the rest only go to the log. A drone's card turns
  the colour of its state.
- **Report card:** when the demonstration reaches its outcome, when every drone has come down,
  or after 120 s (`--report-at=S`), the run pauses and shows **MISSION SUCCESS** or **MISSION
  FAILED** with the first goal missed, every goal ticked or crossed, targets reached, crashes,
  distance and flight time, and per drone its parcel, whether it was sent home, its battery,
  crashes and no-fly entries, with **Replay**.

| Keys | |
|---|---|
| Space, S, R | pause or resume, one step, run again with your orders |
| + and - | faster or slower |
| Left and Right (Shift: 10 s), Home, End | move along the timeline |
| 1 to 9, Tab | select a drone |
| F, O, V | follow the selected drone, overview, switch 3D and 2D |
| P | retro big pixels in the 3D view on or off |
| H, Esc | help; close a card or clear the selection |

## Architecture and design

Hover follows strict **Model-View-Controller**. The model has no UI code. Views only read
immutable snapshots (`WorldSnapshot`, `DroneSnapshot`) and never change the model; everything
the user does goes through the `HoverFacade`.

```mermaid
flowchart LR
  subgraph V["View"]
    direction TB
    App["HoverApp<br/>JavaFX window"]
    W3["World3D<br/>3D view"]
    PV["PlanView<br/>top and side views"]
    Cards["SidePanel, DroneCards,<br/>Banner, OutcomeCard"]
    TV["TextView<br/>console mode"]
  end
  subgraph C["Controller"]
    direction TB
    Facade["HoverFacade"]
    Demos["Demonstrations<br/>DemoScenario"]
  end
  subgraph M["Model"]
    direction TB
    Engine["SimulationEngine<br/>fixed 0.01 s step"]
    Missions["MissionRunner<br/>mission steps"]
    Ctrl["FlightController<br/>hover, waypoint, home"]
    Drones["Drones<br/>states, battery, payload"]
    Physics["PhysicsEngine<br/>gravity, drag, wind"]
    World["CollisionDetector<br/>NoFlyZoneMonitor<br/>ReturnHomePolicy"]
    Bus["EventBus"]
    Rec["FlightRecorder"]
  end
  Snap[["WorldSnapshot<br/>DroneSnapshot<br/>read-only"]]

  App -- "pick a demonstration" --> Demos
  Demos -- "scenario" --> Facade
  App -- "run, pause, seek, orders" --> Facade
  Facade --> Engine
  Engine --> Missions --> Ctrl --> Drones
  Engine --> Physics
  Engine --> World
  Drones -- "events" --> Bus
  Missions -- "events" --> Bus
  World -- "events" --> Bus
  Bus --> Rec
  Bus --> World
  Engine --> Snap
  Rec --> Snap
  Snap -.-> App
  Snap -.-> W3
  Snap -.-> PV
  Snap -.-> Cards
  Snap -.-> TV
```

Each step is 0.01 s, and the order is fixed so every run is repeatable:

```mermaid
sequenceDiagram
  participant E as SimulationEngine
  participant R as MissionRunner
  participant C as FlightController
  participant D as Drone
  participant P as PhysicsEngine
  participant W as Collisions and zones
  participant B as EventBus

  loop each drone with a mission
    E->>R: update(dt)
    Note right of R: a finished step picks the next one and its controller
  end
  loop each active drone
    E->>C: decide(drone, dt)
    C-->>E: throttle and thrust direction
  end
  loop each active drone
    E->>D: apply the command, update(dt)
    Note right of D: drains the battery, may warn of low battery
  end
  E->>P: step(dt)
  Note right of P: forces, then velocity, then position, then ground contact (land or crash)
  E->>W: check the drones
  Note right of W: a contact is a crash, a zone entry is logged
  E->>B: deliver()
  Note right of B: every listener hears the step's events once, in order
```

| Pattern | Where |
|---|---|
| Strategy | Flight controllers (`FlightController`), forces (`Force`), wind (`WindField`), air density (`Atmosphere`) |
| State | Drone lifecycle: idle, taking off, flying, landing, landed, crashed |
| Command | Mission steps (take off, go to, hover, pick up, drop payload, land), run by `MissionRunner` |
| Observer | `EventBus` delivers `SimulationEvent`s to every `SimulationListener` (event log, policies) |
| Template Method | `AbstractDrone.ownForces()` calls `extraForces()`, which drone types override |
| Builder | `DroneBuilder` |
| Decorator | `NoisySensor` and `BiasedSensor` wrap a sensor; `GroundContactEngine` wraps the physics engine; `FleetEdits.apply` and `ReturnHome.set` wrap a scenario factory with the user's drones and return-home setting |
| Facade | `HoverFacade`, the one entry point the window uses |
| Null Object | `NullDrone`, `NullFlightController`, `NullMissionStep`, `NullEventPublisher`, `NullSimulationListener`, `NoWind` |

The full UML class, state and sequence diagrams (Mermaid) are in
[`docs/uml/`](docs/uml/README.md). Who owns which part is in [`docs/team.md`](docs/team.md).

## Project structure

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
| `docs/` | UML diagrams, the team split and the screenshots in this README (`docs/images/`) |
| `.claude/docs/` | The Software Requirements Specification (PDF and text) |
| `.github/` | CI workflow, code owners and the pull request template |

## Requirements status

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
| FR14: No-fly zone entry and exit | Complete | `NoFlyZoneMonitor` runs each step; the hospital zone in every demonstration. Drones sent across a zone go round it (`ZoneDetour`, `RouteStep`), and a point inside one is refused |
| FR15: Events to every listener, once, in a fixed order | Complete | `EventBus`, delivered at the end of each step |
| FR16: Automatic return home on low battery | Complete | A scenario switches on `ReturnHomePolicy` with its safe height; the engine watches every drone on a mission, the user's too; the user switches it on or off in the Adjust card or with `--return-home` |
| FR17: 2D and 3D views, drone status, event log | Complete | 3D, top and side views, drone cards, telemetry, event log, timeline |
| FR18: Start, pause, reset, speed | Complete | Plus one-step and timeline seek |
| FR19: Same scenario, same result | Complete | Determinism tests on the engine, demo, controllers and sensors |

Not delivered: the stretch goals (RK4, ode4j adapter, jMonkeyEngine view). Drones are added
and removed between runs: the run starts again with the new set, so it stays repeatable.

## Testing

- **1381 JUnit 5 tests**, all passing, run with `./mvnw verify`.
- **Coverage (JaCoCo):** 99.9% of lines and 99.3% of branches in the model. The build fails
  below 80% line coverage; JavaFX classes are left out of the gate since they need a screen.
- **Mutation testing (PIT):** `./mvnw -Pmutation test-compile org.pitest:pitest-maven:mutationCoverage`
  changes one line of the model, controller and panel code at a time (a comparison, a return
  value, a calculation) and checks that a test fails; the report is in `target/pit-reports/`.
  It is not part of `verify`, as a full run takes several minutes.
- **CI:** GitHub Actions builds and tests every pull request on macOS and Windows.
- **Accuracy tests** check the physics against known formulas (free fall, hover drift, terminal
  velocity), and full-flight tests fly drones through real physics (take-off, waypoints, return
  home, fixed-wing landing, the delivery in every wind, the battery tour).
- **Reviews:** every pull request needed two approvals. Reviewers ran mutation checks and
  edge cases, and each finding got a test.
- **Limitations:** collisions are only checked at the end of each step (fine at our speeds);
  fixed-wing missions are only reliable in light wind; and the views are tested by hand, not by
  automated UI tests.

## Team contributions

| Member | Contributions | Merged PRs |
|--------|---------------|------------|
| Vamsi Mannava (@VamsiMannava03) | Repo setup, Maven layout and Wrapper, CI on macOS and Windows with the JaCoCo gate; `Vector3D`; drone interfaces, quadcopter, hexacopter and fixed-wing, lifecycle states, battery, payloads, `DroneBuilder`, sensors; drone and mission events; mission steps, validation and mission files; the mission editor | #1, #2, #3, #16, #17, #18, #19, #20, #24, #25, #26, #34, #35, #39, #43, #49, #50, #55 |
| Muhammed Bilal (@Attested-paper51) | Obstacles; the event system (`SimulationEvent`, `SimulationListener`, `EventBus` with end-of-step delivery and listener isolation); `CollisionDetector` (FR13); no-fly zones (FR14); `ReturnHomePolicy` (FR16); UML diagrams; README and final slides | #4, #36, #38, #40, #44, #47, #48 |
| Sophakotra Son (@Ulton321) | Simulation engine (fixed-step loop, pause, speed, reset, seek, snapshots, return home and no-fly zones wired in); the JavaFX window: 3D world, top and side views, drone cards, telemetry, event log, timeline, outcome card, block look; demonstrations with live steps, fleet controls; `HoverFacade`, demo scenario, console mode; the shop-to-house delivery with parcel pickup, the battery tour, the event banner, drone state rings, the gliding camera, the mission verdict and the wind on each drone | #31, #32, #42, #51, #57, #60 |
| Taha Oguzhan Ucar (@ozi14) | Physics engine with accuracy tests, atmospheric drag, air density, seeded gusty wind, ground contact, the clock; flight controllers (hover, altitude hold, waypoint, return to home, fixed-wing flight and landing); sensors in the controllers | #5, #21, #22, #23, #28, #29, #30, #33, #37, #45, #46, #53, #54 |



