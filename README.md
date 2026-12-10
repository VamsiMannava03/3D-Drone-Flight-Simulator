# 3D-Drone-Flight-Simulator

Hover is a Java desktop app that simulates drones flying in a 3D world under real physics. Users add drones, plan missions such as take off, fly to a point, hover and land, and watch the results in 2D and 3D views. The simulation models gravity, thrust, drag, wind, battery drain and collisions, so students can test drone behaviour without the cost and risk of a real drone. It is built with MVC and a custom physics engine so new drone types and features can be added without rewriting the system.

## Team

Vamsi Mannava @VamsiMannava03

Muhammed Bilal @Attested-paper51

Taha Oguzhan Ucar @ozi14

Sophakotra Son @Ulton321

## Project Structure

```
.
├── .claude/
│   ├── CLAUDE.md
│   └── docs/
│       ├── SRS.pdf
│       └── SRS.md
├── .github/
│   ├── CODEOWNERS
│   └── pull_request_template.md
├── pom.xml
├── src/
│   ├── main/java/dronesimulation/
│   │   ├── Main.java
│   │   ├── model/
│   │   │   ├── Vector3D.java
│   │   │   └── obstacles/
│   │   │   └── physics/
│   │   ├── controller/
│   │   └── view/
│   └── test/java/dronesimulation/
│       ├── MainTest.java
│       └── model/
│           ├── Vector3DTest.java
│           └── obstacles/
│           └── physics/
└── README.md
```

| Path | Description |
|------|-------------|
| `.claude/CLAUDE.md` | Project context loaded automatically by Claude Code |
| `.claude/docs/` | Software Requirements Specification (original PDF and text copy) |
| `.github/CODEOWNERS` | Code owners requested as reviewers on every PR |
| `.github/pull_request_template.md` | Default description for new pull requests |
| `pom.xml` | Maven build: JDK 25, JUnit 5, JaCoCo |
| `src/main/java/dronesimulation/Main.java` | Application entry point |
| `src/main/java/dronesimulation/model/` | Model: simulation state and logic with no UI code (physics, drones, world, weather) |
| `src/main/java/dronesimulation/model/Vector3D.java` | Immutable 3D vector used for positions, velocities and forces |
| `src/main/java/dronesimulation/model/obstacles/` | Obstacles (boxes and spheres) and collision checks between drones and obstacles |
| `src/main/java/dronesimulation/model/physics/` | Physics engine: `PhysicsEngine` interface, `OwnPhysicsEngine` (semi-implicit Euler), `PhysicsBody`/`PointMass`, forces (`Gravity`, `QuadraticDrag`), `WindField` with the `NoWind` null object |
| `src/main/java/dronesimulation/controller/` | Controller: turns user input into commands on the model |
| `src/main/java/dronesimulation/view/` | Views: draw read-only snapshots of the model and never modify it |
| `src/test/java/dronesimulation/` | JUnit 5 tests, mirroring the `src/main/java/dronesimulation/` package layout |

## Setup and Run

Requires JDK 25 and Maven 3.9 or newer.

```bash
./mvnw verify          # compile, run all JUnit tests and check coverage
./mvnw javafx:run      # open the Hover window (3D view, top and side views)
./mvnw javafx:run -Djavafx.args=text                 # the same demo in the console
./mvnw javafx:run -Djavafx.args=--seed=7             # another gust pattern
./mvnw javafx:run "-Djavafx.args=--report-at=40"       # show the outcome card after 40 s
./mvnw javafx:run "-Djavafx.args=--screenshot=shots/hover.png --screenshot-at=6"
```

On Windows use `mvnw.cmd` in place of `./mvnw`; in PowerShell keep the quotes around
`"-Djavafx.args=..."`. `--wind=S` sets the steady wind in m/s (0 to 12).

The demo flies four quadcopters with the team's hover and waypoint controllers over a small
town in seeded gusty wind, and a fixed-wing plane that is launched from a field south-west of
the town, flies a mission west of it and lands; the same seed and wind always give the same
flight. All five reach their targets; to see a crash, select a drone and double-click the
ground beyond a tower, so it flies through the tower at its height. A plane sent somewhere
circles the point, no lower than 15 m; a plane that is landing cannot be sent. The console mode prints the events as they happen and ends with the flight report.

### The window

The window has a cartoon block-game look. The 3D world is built from blocks: stepped ground
with grass tops and earth sides, block water, cube trees, stair-step roofs, towers with rows of
lit windows, blocky clouds and blocky drones. Each drone leaves a see-through ribbon
that tapers off behind it, and each target is an open block frame over a dotted column. Far hills fade into a stepped haze under a soft blue sky.
The 3D view is drawn at full resolution with smoothed edges, so the details stay clear; press
**P** for a retro look, drawn at half the resolution and enlarged with hard edges under a
dithered sky. The panels use square corners, hard shadows, a small retro palette and two
bundled pixel fonts, Silkscreen and VT323 (both under the SIL Open Font License, see
`src/main/resources/dronesimulation/view/fx/fonts/`).

- **Top bar:** pause or resume, one 0.01 s step, start again, speed from 1/4x to 8x,
  **Report**, **?** for help, a LIVE or PAUSED chip and the clock.
- **3D view or Top and side views**, switched at the top left. Click a drone to select it,
  double-click it to follow it, and double-click the ground to send the selected drone there
  at its height. Drag to turn, right-drag to move and scroll to zoom the 3D camera.
- **Side panel:** the **Scenario** card (five wind presets from calm to storm, the seed and a
  dice button; changing them starts a new run), a live card per drone (state, height, speed,
  distance to go, throttle; click to select, double-click to follow), a telemetry chart of the
  last 30 s and the time-stamped event log (click an event to select its drone).
- **Timeline** along the bottom: a mark for every event; click or drag to jump to any moment.
  Jumping back replays the run with the orders you gave, so it is the same flight.
- **Toasts** pop up for crashes, landings and targets reached. Hitting a building or another
  drone is a crash (found by the `CollisionDetector`), and the wreck falls to the ground,
  carried by the wind. The log and toasts show the simulation's own events, as the drones,
  missions and collision detector publish them.
- **Outcome card:** when every drone has come down, or after 60 s (`--report-at=S`), the run
  pauses and shows targets reached, crashes, distance flown and flight time, and each drone's
  outcome, with **Replay**.

| Keys | |
|---|---|
| Space, S, R | pause or resume, one step, start again |
| + and - | faster or slower |
| Left and Right (Shift: 10 s), Home, End | move along the timeline |
| 1 to 9, Tab | select a drone |
| F, O, V | follow the selected drone, overview, switch 3D and 2D |
| P | retro big pixels in the 3D view on or off |
| H, Esc | help; close a card or clear the selection |

## Progress so Far

| Functional Requirement (from SRS) | Status | Notes |
|---|---|---|
| Maven MVC project layout | Complete | Model, controller and view packages |
| `Vector3D` math class | Complete | Immutable, rejects NaN and infinite values |
| FR3: Physics engine (gravity, thrust, drag) | In progress | Being built this phase |
| FR13: Collision detection with obstacles | Complete | Drones that hit a building or each other crash |
| FR1, FR9, FR10: Drones, flight controllers, missions | Not started | Planned for Phase 3 |
| FR17, FR18: JavaFX 2D and 3D views, controls | Complete | 3D view, top and side views, drone cards, telemetry, event log, timeline, outcome card; pause, step, reset, speed, send drones, wind and seed |

## Testing So Far

- JUnit 5 unit tests, run with `mvn test`
- 46 tests, all passing: 15 for `Vector3D`, 30 for obstacles, 1 for `Main`

## Next Steps (Phase 3)

- Finish the physics engine and connect obstacle collisions to it so a drone crashes on contact
- Add drones, flight controllers and missions
- Build the JavaFX views and a console run of one full flight

## Team Contributions

| Member | Contributions This Phase | Commits |
|--------|--------------------------|---------|
| Vamsi Mannava (@VamsiMannava03) | Repo setup (starter project, SRS, PR template, CODEOWNERS); Maven project layout; `Vector3D` class and unit tests (in progress) | 9 |
| Muhammed Bilal (@Attested-paper51) | Obstacles for collision detection (FR13): `Obstacle`, `BoxObstacle`, `SphereObstacle`, `ObstacleField` in `model/obstacles/`, with 30 unit tests; reviewed PR #3 | 2 |
| Sophakotra Son (@Ulton321) | Built an early prototype demo outside this repo to show the team the target look and features of the simulator | 0 |
| Taha Oguzhan Ucar (@ozi14) | Physics v1 (`model/physics/`): `PhysicsEngine` interface and `OwnPhysicsEngine` with semi-implicit Euler integration; `PhysicsBody` and `PointMass`; `Force` strategy with `Gravity` and `QuadraticDrag` (drag uses airspeed relative to the wind); `WindField` with the `NoWind` null object; `PhysicsConstants`; `Vector3D.UP`. Unit tests for every physics class, plus accuracy tests for free fall, hover drift and terminal velocity, and a determinism test | 1 |



