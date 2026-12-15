# Controller and views

Packages `dronesimulation.controller`, `dronesimulation.view` and its sub-packages. The window
and the console talk to the model only through `HoverFacade`. A run is a scenario factory: a
demonstration builds one from a seed and a `Wind`, and the user's changes wrap it (Decorator)
before the facade loads it. The views only read `WorldSnapshot`s, which carry the drones with
their specifications and the wind of the moment.

## Controller

```mermaid
classDiagram
  direction LR

  class HoverFacade {
    +advance(double realSeconds) WorldSnapshot
    +togglePause() boolean
    +stepOnce() WorldSnapshot
    +rerun() WorldSnapshot
    +reset() WorldSnapshot
    +setSpeed(double timeScale)
    +seek(double time) WorldSnapshot
    +flyTo(String droneId, Vector3D point) boolean
    +checkMission(String droneId, MissionPlan plan) List~Problem~
    +flyMission(String droneId, MissionPlan plan)
    +load(Function~SimulationClock, Scenario~ factory) WorldSnapshot
    +snapshot() WorldSnapshot
    +report() FlightReport
  }
  class SimulationEngine
  class Demonstration {
    <<record>>
    +title() String
    +steps() List~Step~
    +wind() Wind
    +seed() long
    +factory(long seed, Wind wind) Function~SimulationClock, Scenario~
    +factory(long seed, Wind wind, double parcel) Function~SimulationClock, Scenario~
    +parcel() Optional~Parcel~
    +progress(WorldSnapshot s) List~Boolean~
    +finished(WorldSnapshot s) boolean
    +outcomeReached(WorldSnapshot s) boolean
  }
  class Step {
    <<record>>
    +text() String
    +check() Predicate~WorldSnapshot~
    +tryThis(String text)$ Step
  }
  class Parcel {
    <<record>>
    +usual() double
    +heaviest() double
  }
  class Demonstrations {
    <<utility>>
    +ALL$ List~Demonstration~
    +EMPTY$ Demonstration
    +DELIVERY$ Demonstration
    +heaviestParcel()$ double
  }
  class DemoScenario {
    <<utility>>
    +DEFAULT_WIND$ Wind
    +factory(long seed, Wind wind)$ Function~SimulationClock, Scenario~
  }
  class Wind {
    <<record>>
    +speed() double
    +from() Compass
    +gusts() Gusts
    +withSpeed(double speed) Wind
    +withFrom(Compass from) Wind
    +withGusts(Gusts gusts) Wind
    +field(long seed, SimulationClock clock) GustyWind
    +describe() String
  }
  class Gusts {
    <<enumeration>>
    NONE
    LIGHT
    MODERATE
    STRONG
  }
  class FleetEdits {
    +add(Added drone) FleetEdits
    +remove(String id) FleetEdits
    +problem(Added drone, WorldSnapshot now) String
    +apply(Function~SimulationClock, Scenario~ base) Function~SimulationClock, Scenario~
  }
  class Added {
    <<record>>
    +type() DroneType
    +payload() double
    +mass() double
    +maxThrust() double
    +battery() double
    +withId(String id) Added
  }
  class ReturnHome {
    <<utility>>
    +DEFAULT_HEIGHT$ double
    +isOn(Function~SimulationClock, Scenario~ factory)$ boolean
    +set(Function~SimulationClock, Scenario~ base, boolean on)$ Function~SimulationClock, Scenario~
  }

  HoverFacade --> SimulationEngine : controls
  Demonstrations o-- Demonstration
  Demonstration o-- Step
  Demonstration ..> Parcel : offers
  Demonstration --> Wind
  Wind --> Gusts
  Wind ..> GustyWind : builds
  Demonstrations ..> DemoScenario : uses the town and forces
  FleetEdits o-- Added
  FleetEdits ..> Scenario : decorates the factory
  ReturnHome ..> Scenario : decorates the factory
```

## Views

```mermaid
classDiagram
  direction LR

  class WorldSnapshot {
    <<record>>
    +time() double
    +drones() List~DroneSnapshot~
    +obstacles() List~Obstacle~
    +events() List~FlightEvent~
    +zones() List~NoFlyZone~
    +wind() Vector3D
  }
  class DroneSnapshot {
    <<record>>
    +position() Vector3D
    +mass() double
    +batteryLevel() double
    +maxThrust() double
    +batteryCapacity() double
    +missionStep() String
    +wind() Vector3D
  }
  class HoverApp {
    +render(WorldSnapshot snapshot)
  }
  class TextView {
    +render(WorldSnapshot snapshot)
  }
  class World3D {
    +update(WorldSnapshot snapshot)
    +setFollowing(boolean follow)
    +focusOn(String droneId)
    +setOnStopFollowing(Runnable action)
  }
  class OrbitCamera {
    +follow(double[] point, double dt, double rate)
    +glideTo(double[] point, double distance, double pitch)
    +glide(double dt)
  }
  class EventAlerts {
    <<utility>>
    +of(FlightEvent event)$ Alert
  }
  class DronePhase {
    <<enumeration>>
    NORMAL
    LOW_BATTERY
    RETURNING_HOME
    CRASHED
    +of(DroneSnapshot d, List events)$ DronePhase
  }
  class MissionSummary {
    <<record>>
    +of(WorldSnapshot snapshot, List steps, List progress)$ MissionSummary
    +verdict() Verdict
    +goals() List
    +drones() List
  }
  class WindEffect {
    <<utility>>
    +speed(DroneSnapshot d)$ double
    +relation(DroneSnapshot d)$ Relation
    +lean(DroneSnapshot d)$ double
    +line(DroneSnapshot d)$ String
  }
  class Banner
  class OutcomeCard
  class WindStreaks {
    ~advance(Vector3D wind, double seconds, double[] centre)
    ~draw(MeshBuilder out, Vector3D wind, double time, double width)
  }
  class PlanView {
    +update(WorldSnapshot snapshot)
  }
  class WindLabel {
    <<utility>>
    +calm(Vector3D wind)$ boolean
    +from(Vector3D wind)$ Compass
    +describe(Vector3D wind)$ String
  }
  class StatusLines {
    <<utility>>
    +of(DroneSnapshot drone)$ List
    +specs(DroneSnapshot drone)$ String
    +hoverThrottle(DroneSnapshot drone)$ String
  }
  class ScenarioCard
  class FleetCard
  class DemonstrationCard
  class DroneCards

  WorldSnapshot o-- DroneSnapshot
  HoverApp --> HoverFacade : user actions
  HoverApp --> World3D
  HoverApp --> PlanView
  HoverApp --> ScenarioCard : wind, seed, return home
  HoverApp --> FleetCard : add and remove drones
  HoverApp --> DemonstrationCard
  HoverApp --> DroneCards
  World3D --> WindStreaks : gusts drawn like a wind icon
  World3D --> OrbitCamera : glides, trails ahead of the drone
  World3D ..> DronePhase : ring, tag, line home
  DroneCards ..> DronePhase : card highlight
  DroneCards ..> WindEffect : wind line
  World3D ..> WindEffect : wind arrow
  HoverApp --> Banner : loud events
  HoverApp ..> EventAlerts : how loud
  HoverApp --> OutcomeCard
  OutcomeCard ..> MissionSummary : verdict, goals, per drone
  PlanView ..> WindLabel : wind in the header
  DroneCards ..> StatusLines
  World3D ..> WorldSnapshot : reads
  PlanView ..> WorldSnapshot : reads
  TextView ..> WorldSnapshot : reads
```

## Starting a run with the user's settings

Changing the wind, the seed, the drones or the return-home switch starts the demonstration
again from the start, so the same settings always give the same flight (FR19).

```mermaid
sequenceDiagram
  actor User
  participant Card as ScenarioCard
  participant App as HoverApp
  participant Demo as Demonstration
  participant Fleet as FleetEdits
  participant RH as ReturnHome
  participant Facade as HoverFacade
  participant Engine as SimulationEngine

  User->>Card: pick a wind, or switch return home
  Card->>App: newRun(seed, wind) or switchReturnHome(on)
  App->>Demo: factory(seed, wind)
  Demo-->>App: factory
  App->>Fleet: apply(factory)
  Fleet-->>App: factory with the user's drones
  App->>RH: set(factory, on)
  RH-->>App: factory with the policy on or off
  App->>Facade: load(factory)
  Facade->>Engine: load and reset
  Engine-->>Facade: first snapshot
  Facade-->>App: WorldSnapshot
  App->>App: show it in every view
```
