# UML Diagrams

Class, state and sequence diagrams for Hover, written in Mermaid as the SRS asks. GitHub draws
them when you open a file. In IntelliJ, install the Mermaid plugin to see them in the Markdown
preview.

| File | What it shows |
|---|---|
| [README.md](README.md) | How the main parts connect, and where each design pattern is used |
| [drones.md](drones.md) | Drones, their lifecycle states, battery, payload, builder and sensors |
| [missions-and-control.md](missions-and-control.md) | Mission steps, the mission runner and the flight controllers |
| [physics.md](physics.md) | The physics engine, forces, wind, air and the clock |
| [events-and-world.md](events-and-world.md) | Events, the event bus, obstacles, collisions, no-fly zones and return home |
| [sequences.md](sequences.md) | One simulation step, a low-battery return home, and a collision |
| [controller-and-views.md](controller-and-views.md) | The facade, demonstrations, wind and run settings, and the views that read snapshots |

Each diagram shows the public methods that matter for the design, not every getter. Update the
diagram when a class changes.

## Overview

The model is split into packages that each do one job. The engine owns the loop, the drones
and missions decide what to do, the physics moves the bodies, and the world and events report
what happened. Views only read snapshots.

```mermaid
classDiagram
  direction LR

  class SimulationEngine {
    +step()
    +advance(double realSeconds) int
    +pause()
    +resume()
    +reset()
    +snapshot() WorldSnapshot
  }
  class Scenario {
    <<record>>
    +forces() List~Force~
    +pilots() List~Pilot~
  }
  class Pilot {
    <<record>>
    +drone() Drone
    +controller() FlightController
  }
  class WorldSnapshot {
    <<record>>
  }
  class Drone {
    <<interface>>
  }
  class PhysicsBody {
    <<interface>>
  }
  class PhysicsEngine {
    <<interface>>
  }
  class Force {
    <<interface>>
  }
  class FlightController {
    <<interface>>
  }
  class MissionRunner
  class MissionStep {
    <<interface>>
  }
  class EventPublisher {
    <<interface>>
  }
  class EventBus
  class SimulationListener {
    <<interface>>
  }
  class ObstacleField
  class CollisionDetector
  class NoFlyZoneMonitor
  class ReturnHomePolicy
  class HoverFacade
  class HoverApp
  class TextView

  SimulationEngine --> Scenario : builds on reset
  SimulationEngine --> PhysicsEngine : steps
  SimulationEngine ..> WorldSnapshot : creates
  Scenario o-- Pilot
  Scenario o-- Force
  Pilot --> Drone
  Pilot --> FlightController
  PhysicsBody <|-- Drone
  PhysicsEngine o-- PhysicsBody
  PhysicsEngine ..> Force : applies
  MissionRunner --> Drone
  MissionRunner o-- MissionStep
  MissionStep ..> FlightController : supplies
  Drone ..> EventPublisher : publishes to
  MissionRunner ..> EventPublisher : publishes to
  EventPublisher <|.. EventBus
  EventBus o-- SimulationListener : delivers to
  SimulationListener <|.. ReturnHomePolicy
  ReturnHomePolicy --> MissionRunner : diverts
  CollisionDetector --> ObstacleField
  CollisionDetector ..> EventPublisher : publishes to
  NoFlyZoneMonitor ..> EventPublisher : publishes to
  HoverFacade --> SimulationEngine : controls
  HoverApp --> HoverFacade : user actions
  HoverApp ..> WorldSnapshot : reads
  TextView ..> WorldSnapshot : reads

```

## Design patterns

| Pattern | Where |
|---|---|
| Strategy | `FlightController` (hover, altitude hold, waypoint, return to home), `Force`, `WindField`, `Atmosphere` |
| State | `DroneState` with `IdleState`, `TakingOffState`, `FlyingState`, `LandingState`, `LandedState`, `CrashedState` |
| Command | `MissionStep` (take off, go to, hover, drop payload, land), run by `MissionRunner` |
| Observer | `EventBus` delivers `SimulationEvent`s to every `SimulationListener` |
| Template Method | `AbstractDrone.ownForces()` is final and calls `extraForces()`, which subclasses can override |
| Builder | `DroneBuilder` |
| Decorator | `BiasedSensor` and `NoisySensor` wrap a `Sensor`; `GroundContactEngine` wraps a `PhysicsEngine`; `FleetEdits.apply` and `ReturnHome.set` wrap a scenario factory |
| Facade | `HoverFacade`, the one entry point the window and console use |
| Null Object | `NullDrone`, `NullDroneState`, `NullFlightController`, `NullMissionStep`, `NullEventPublisher`, `NullSimulationListener`, `NoWind` |
