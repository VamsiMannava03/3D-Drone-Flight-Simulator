# Drones

Package `dronesimulation.model.drones`.

## Classes

A `Drone` is a `PhysicsBody` that also has a battery, a lifecycle state and an optional payload.
`AbstractDrone` holds the shared code. Quadcopter and hexacopter differ only in their numbers,
which come from `DroneType`. `DroneBuilder` fills in the type's defaults so a caller only sets
what it wants to change.

```mermaid
classDiagram
  direction TB

  class PhysicsBody {
    <<interface>>
    +getPosition() Vector3D
    +setPosition(Vector3D position)
    +getVelocity() Vector3D
    +setVelocity(Vector3D velocity)
    +getMass() double
    +isActive() boolean
    +ownForces() Vector3D
    +getDragArea() DragArea
    +onGroundContact(double verticalSpeed)
  }
  class Drone {
    <<interface>>
    +getId() String
    +getState() DroneState
    +getBatteryLevel() double
    +getBatteryCapacity() double
    +getMaxThrust() double
    +getRadius() double
    +setThrottle(double throttle)
    +setThrustDirection(Vector3D direction)
    +update(double dt)
    +takeOff()
    +climbComplete()
    +land()
    +crash()
    +isLanded() boolean
    +isCrashed() boolean
    +getPayload() Optional~Payload~
    +attachPayload(Payload payload)
    +releasePayload()
    +setEvents(EventPublisher events)
  }
  class AbstractDrone {
    <<abstract>>
    +SAFE_LANDING_SPEED double$
    +LOW_BATTERY_LEVEL double$
    -id String
    -battery Battery
    -payload Payload
    -state DroneState
    -events EventPublisher
    +ownForces() Vector3D
    #extraForces() Vector3D
    +update(double dt)
    +onGroundContact(double verticalSpeed)
  }
  class Quadcopter
  class Hexacopter
  class NullDrone

  class DroneType {
    <<enumeration>>
    QUADCOPTER
    HEXACOPTER
    +newBattery() Battery
  }
  class DroneBuilder {
    +DroneBuilder(DroneType type, String id)
    +mass(double mass) DroneBuilder
    +maxThrust(double maxThrust) DroneBuilder
    +radius(double radius) DroneBuilder
    +battery(double capacity, double fullThrottlePower) DroneBuilder
    +position(Vector3D position) DroneBuilder
    +build() Drone
  }
  class Battery {
    +drain(double throttle, double dt)
    +getLevel() double
    +isEmpty() boolean
  }
  class Payload {
    <<record>>
    +mass() double
  }
  class DroneState {
    <<interface>>
    +name() String
    +takeOff() DroneState
    +climbComplete() DroneState
    +land() DroneState
    +touchDown() DroneState
    +crash() DroneState
  }
  class EventPublisher {
    <<interface>>
  }

  PhysicsBody <|-- Drone
  Drone <|.. AbstractDrone
  Drone <|.. NullDrone
  AbstractDrone <|-- Quadcopter
  AbstractDrone <|-- Hexacopter
  AbstractDrone *-- Battery
  AbstractDrone o-- Payload
  AbstractDrone --> DroneState : current state
  AbstractDrone --> EventPublisher : publishes to
  DroneBuilder ..> DroneType : reads defaults
  DroneBuilder ..> Drone : builds
```

## Lifecycle states

Each state is a singleton. A state returns the next state for the actions it allows and throws
`IllegalStateException` for the rest. Any state can crash, and nothing leaves `CRASHED`.

```mermaid
classDiagram
  direction LR
  class DroneState {
    <<interface>>
  }
  class AbstractDroneState {
    <<abstract>>
    +crash() DroneState
  }
  class NullDroneState
  DroneState <|.. AbstractDroneState
  DroneState <|.. NullDroneState
  AbstractDroneState <|-- IdleState
  AbstractDroneState <|-- TakingOffState
  AbstractDroneState <|-- FlyingState
  AbstractDroneState <|-- LandingState
  AbstractDroneState <|-- LandedState
  AbstractDroneState <|-- CrashedState
```

```mermaid
stateDiagram-v2
  [*] --> IDLE
  IDLE --> TAKING_OFF : takeOff()
  TAKING_OFF --> FLYING : climbComplete()
  TAKING_OFF --> LANDING : land()
  FLYING --> LANDING : land()
  LANDING --> LANDED : touchDown()
  LANDED --> TAKING_OFF : takeOff()
  IDLE --> CRASHED : crash()
  TAKING_OFF --> CRASHED : crash()
  FLYING --> CRASHED : crash()
  LANDING --> CRASHED : crash()
  LANDED --> CRASHED : crash()
  CRASHED --> [*]
```

Ground contact drives the last part. A drone that touches the ground faster than
`SAFE_LANDING_SPEED` (3 m/s) while active crashes. At a safe speed, a landing drone touches
down, and a flying drone lands and touches down in the same step. A drone still taking off
ignores the ground.
The drone publishes `TOOK_OFF`, `LANDED`, `CRASHED`, `LOW_BATTERY`, `BATTERY_DEPLETED` and
`PAYLOAD_DROPPED` on its `EventPublisher`.

## Sensors

Package `dronesimulation.model.drones.sensors`. Sensors are decorators: each one wraps another
sensor and changes its reading, so noise and bias can be stacked in any order.

```mermaid
classDiagram
  direction LR
  class Sensor {
    <<interface>>
    +read(Drone drone) Vector3D
  }
  class Sensors {
    +POSITION Sensor$
    +VELOCITY Sensor$
  }
  class BiasedSensor {
    +BiasedSensor(Sensor sensor, Vector3D offset)
    +read(Drone drone) Vector3D
  }
  class NoisySensor {
    +NoisySensor(Sensor sensor, double sigma, Random random)
    +read(Drone drone) Vector3D
  }
  Sensor <|.. BiasedSensor
  Sensor <|.. NoisySensor
  BiasedSensor o-- Sensor : wraps
  NoisySensor o-- Sensor : wraps
  Sensors ..> Sensor : provides
```
