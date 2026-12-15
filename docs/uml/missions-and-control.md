# Missions and Flight Control

## Missions

Package `dronesimulation.model.missions`. Each mission step is a command. `MissionRunner` starts
the current step, runs it each step, and moves on when it is complete. Every step also gives
the `FlightController` that should fly the drone while it runs. `divert` swaps in a new plan,
which is how the return-home policy sends a drone home.

```mermaid
classDiagram
  direction TB

  class MissionStep {
    <<interface>>
    +isValidFor(Drone drone) boolean
    +start(Drone drone)
    +execute(Drone drone, double dt)
    +isComplete(Drone drone) boolean
    +copy() MissionStep
    +controller() FlightController
  }
  class TakeOffStep {
    +TakeOffStep(double altitude)
  }
  class GoToStep {
    +GoToStep(Vector3D target)
    +getTarget() Vector3D
  }
  class HoverStep {
    +HoverStep(double duration)
  }
  class DropPayloadStep
  class PickUpPayloadStep {
    +MAX_LOAD_SHARE$ double
    +PickUpPayloadStep(Payload payload, List~MissionStep~ ifRefused)
    +heaviestFor(Drone drone) double$
    +canLift(Drone drone) boolean
    +getRefusal() Optional~String~
    +getIfRefused() List~MissionStep~
  }
  class LandStep
  class NullMissionStep

  class MissionPlan {
    <<record>>
    +steps() List~MissionStep~
  }
  class MissionRunner {
    +MissionRunner(MissionPlan plan, Drone drone)
    +update(double dt)
    +getController() FlightController
    +getCurrentStep() MissionStep
    +abort()
    +divert(MissionPlan plan)
    +setEvents(EventPublisher events)
    +isComplete() boolean
    +isAborted() boolean
    +getFailure() Optional~String~
  }
  class MissionValidator {
    +validate(MissionPlan plan, Drone drone) List~Problem~$
  }
  class Problem {
    <<record>>
    +index() int
    +message() String
  }
  class MissionFile {
    +load(Path path) MissionPlan$
    +save(MissionPlan plan, Path path)$
    +parse(String text) MissionPlan$
    +format(MissionPlan plan) String$
  }

  MissionStep <|.. TakeOffStep
  MissionStep <|.. GoToStep
  MissionStep <|.. HoverStep
  MissionStep <|.. DropPayloadStep
  MissionStep <|.. PickUpPayloadStep
  MissionStep <|.. LandStep
  MissionStep <|.. NullMissionStep
  MissionPlan o-- MissionStep
  MissionRunner ..> MissionPlan : copies steps from
  MissionRunner *-- MissionStep : runs
  MissionRunner --> Drone : commands
  MissionRunner ..> EventPublisher : publishes to
  MissionValidator ..> MissionPlan : checks
  MissionValidator ..> Problem : returns
  MissionFile ..> MissionPlan : reads and writes
```

`MissionRunner` publishes `MISSION_STEP_DONE` after each step and `MISSION_COMPLETE` at the end.

## Flight controllers

Package `dronesimulation.model.control`. Controllers are strategies: each one turns the drone's
position and velocity into a throttle and a thrust direction. `PositionLoop` is the shared
position and velocity loop the controllers use inside.

```mermaid
classDiagram
  direction TB

  class FlightController {
    <<interface>>
    +decide(Drone drone, double dt) ControlCommand
    +hasArrived(Drone drone) boolean
    +target() Optional~Vector3D~
    +reset()
  }
  class HoverController {
    +HoverController(Vector3D target)
  }
  class AltitudeHoldController {
    +AltitudeHoldController(double altitude)
  }
  class WaypointController {
    +WaypointController(Vector3D target)
  }
  class ReturnToHomeController {
    +ReturnToHomeController(Vector3D home)
    +getReturnAltitude() double
  }
  class NullFlightController
  class ControlCommand {
    <<record>>
    +throttle() double
    +direction() Vector3D
  }
  class ControlGains {
    <<record>>
    +positionGain() double
    +velocityGain() double
    +integralGain() double
  }
  class PositionLoop {
    +threeAxis(ControlGains gains) PositionLoop$
    +verticalOnly(ControlGains gains) PositionLoop$
  }

  FlightController <|.. HoverController
  FlightController <|.. AltitudeHoldController
  FlightController <|.. WaypointController
  FlightController <|.. ReturnToHomeController
  FlightController <|.. NullFlightController
  FlightController ..> ControlCommand : returns
  HoverController *-- PositionLoop
  AltitudeHoldController *-- PositionLoop
  WaypointController *-- PositionLoop
  ReturnToHomeController *-- PositionLoop
  PositionLoop --> ControlGains
```
