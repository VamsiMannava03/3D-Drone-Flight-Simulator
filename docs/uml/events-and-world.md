# Events and World

## Events

Package `dronesimulation.model.events`. This is the Observer pattern. Drones, mission runners
and the world publish events to an `EventPublisher` during a step. The `EventBus` stamps each
one with the current time and queues it, then `deliver()` hands them all to every listener at
the end of the step. A listener that throws is counted and skipped, so it cannot stop the
simulation or the other listeners.

```mermaid
classDiagram
  direction TB

  class EventPublisher {
    <<interface>>
    +publish(SimulationEventType type, String droneId, String details)
  }
  class NullEventPublisher {
    +INSTANCE NullEventPublisher$
  }
  class EventBus {
    -time double
    -pending List~SimulationEvent~
    -listeners List~SimulationListener~
    +setTime(double time)
    +getTime() double
    +subscribe(SimulationListener listener)
    +unsubscribe(SimulationListener listener)
    +publish(SimulationEventType type, String droneId, String details)
    +deliver()
    +getPendingCount() int
    +getListenerCount() int
    +getFailedDeliveries() int
    +getLastFailure() Optional~Throwable~
  }
  class SimulationListener {
    <<interface>>
    +onEvent(SimulationEvent event)
  }
  class NullSimulationListener {
    +INSTANCE NullSimulationListener$
  }
  class SimulationEvent {
    <<record>>
    +type() SimulationEventType
    +time() double
    +droneId() String
    +details() String
    +describe() String
  }
  class SimulationEventType {
    <<enumeration>>
    TOOK_OFF
    LANDED
    CRASHED
    COLLISION
    LOW_BATTERY
    BATTERY_DEPLETED
    PAYLOAD_DROPPED
    PAYLOAD_PICKED_UP
    PAYLOAD_REFUSED
    MISSION_STEP_DONE
    MISSION_COMPLETE
    ZONE_ENTERED
    ZONE_EXITED
    RETURN_HOME
  }

  EventPublisher <|.. EventBus
  EventPublisher <|.. NullEventPublisher
  SimulationListener <|.. NullSimulationListener
  EventBus o-- SimulationListener : delivers to
  EventBus *-- SimulationEvent : queues
  SimulationEvent --> SimulationEventType
  SimulationListener ..> SimulationEvent : receives
```

Who publishes what:

| Publisher | Events |
|---|---|
| Drone | `TOOK_OFF`, `LANDED`, `CRASHED`, `LOW_BATTERY`, `BATTERY_DEPLETED`, `PAYLOAD_DROPPED` |
| `MissionRunner` | `MISSION_STEP_DONE`, `MISSION_COMPLETE`, `PAYLOAD_PICKED_UP`, `PAYLOAD_REFUSED` |
| `CollisionDetector` | `COLLISION` |
| `NoFlyZoneMonitor` | `ZONE_ENTERED`, `ZONE_EXITED` |
| `ReturnHomePolicy` | `RETURN_HOME` |

## Obstacles

Package `dronesimulation.model.obstacles`. Every obstacle knows its distance to a point, so a
drone, which is a sphere, hits an obstacle when that distance is no more than its radius.

```mermaid
classDiagram
  direction LR

  class Obstacle {
    <<abstract>>
    -id String
    +getId() String
    +distanceTo(Vector3D point) double*
    +contains(Vector3D point) boolean
    +collidesWith(Vector3D center, double radius) boolean
  }
  class BoxObstacle {
    +BoxObstacle(String id, Vector3D min, Vector3D max)
  }
  class SphereObstacle {
    +SphereObstacle(String id, Vector3D center, double radius)
  }
  class ObstacleField {
    +add(Obstacle obstacle)
    +remove(String id) boolean
    +find(String id) Obstacle
    +findCollision(Vector3D center, double radius) Obstacle
    +hasCollision(Vector3D center, double radius) boolean
    +getObstacles() List~Obstacle~
  }

  Obstacle <|-- BoxObstacle
  Obstacle <|-- SphereObstacle
  ObstacleField o-- Obstacle
```

## World

Package `dronesimulation.model.world`. These classes watch the drones after physics has moved
them and report what happened through the event bus.

- `CollisionDetector` finds every drone that touches an obstacle or another drone, publishes a
  `COLLISION` for each hit, then crashes those drones. Every collision is a crash.
- `NoFlyZoneMonitor` keeps track of which zones each drone is inside, and publishes
  `ZONE_ENTERED` and `ZONE_EXITED` when that changes. A zone is an upright cylinder from the
  ground up to its ceiling.
- `ReturnHomePolicy` listens for `LOW_BATTERY`. It diverts that drone's mission to one step
  that flies it home with `ReturnToHomeController` (climb to a safe height, fly over home and
  land), then publishes `RETURN_HOME`.

```mermaid
classDiagram
  direction TB

  class CollisionDetector {
    +HIT_OBSTACLE String$
    +HIT_DRONE String$
    +CollisionDetector(ObstacleField obstacles, EventPublisher events)
    +check(List~Drone~ drones) List~String~
  }
  class NoFlyZone {
    <<record>>
    +id() String
    +centreX() double
    +centreY() double
    +radius() double
    +ceiling() double
    +contains(Vector3D point) boolean
  }
  class ZoneDetour {
    <<utility>>
    +MARGIN double$
    +route(Vector3D from, Vector3D to, List~NoFlyZone~ zones)$ List~Vector3D~
    +crosses(Vector3D from, Vector3D to, NoFlyZone zone)$ boolean
    +zoneAt(Vector3D point, List~NoFlyZone~ zones)$ Optional~NoFlyZone~
  }
  class RouteStep {
    +RouteStep(List~Vector3D~ points, String around)
    +getTarget() Vector3D
    +controller() FlightController
  }
  class NoFlyZoneMonitor {
    +NoFlyZoneMonitor(List~NoFlyZone~ zones, EventPublisher events)
    +check(List~Drone~ drones)
    +getZonesOf(String droneId) List~String~
    +getZones() List~NoFlyZone~
  }
  class ReturnHomePolicy {
    +DEFAULT_SAFE_HEIGHT double$
    +ReturnHomePolicy(EventPublisher events)
    +ReturnHomePolicy(EventPublisher events, double safeHeight)
    +watch(Drone drone, MissionRunner runner, Vector3D home)
    +unwatch(String droneId)
    +unwatchAll()
    +isGoingHome(String droneId) boolean
    +onEvent(SimulationEvent event)
  }
  class ObstacleField
  class EventPublisher {
    <<interface>>
  }
  class SimulationListener {
    <<interface>>
  }
  class MissionRunner
  class Drone {
    <<interface>>
  }

  CollisionDetector --> ObstacleField
  CollisionDetector --> EventPublisher : publishes to
  CollisionDetector ..> Drone : crashes
  NoFlyZoneMonitor o-- NoFlyZone
  ZoneDetour ..> NoFlyZone : plans the way round
  RouteStep ..> ZoneDetour : flies its points
  NoFlyZoneMonitor --> EventPublisher : publishes to
  SimulationListener <|.. ReturnHomePolicy
  ReturnHomePolicy --> EventPublisher : publishes to
  ReturnHomePolicy --> MissionRunner : diverts
  ReturnHomePolicy --> Drone : watches

```
