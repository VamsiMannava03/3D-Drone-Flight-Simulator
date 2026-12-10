# Physics

Package `dronesimulation.model.physics`. `OwnPhysicsEngine` moves point masses with
semi-implicit Euler in fixed steps of `TIME_STEP` (0.01 s). `GroundContactEngine` is a
decorator: it runs the wrapped engine, then stops bodies at `z = 0` and tells them how fast they
hit. Forces, wind and air density are strategies, so each one can be swapped without changing
the engine. Gusty wind takes a seed and the simulation clock, so the same run always gives the
same gusts.

```mermaid
classDiagram
  direction TB

  class PhysicsEngine {
    <<interface>>
    +addBody(PhysicsBody body)
    +removeBody(PhysicsBody body) boolean
    +getBodies() List~PhysicsBody~
    +step(double dt)
  }
  class OwnPhysicsEngine {
    +OwnPhysicsEngine(List~Force~ globalForces)
    +step(double dt)
  }
  class GroundContactEngine {
    +GroundContactEngine(PhysicsEngine wrapped)
    +step(double dt)
  }
  class PhysicsBody {
    <<interface>>
    +getPosition() Vector3D
    +getVelocity() Vector3D
    +getMass() double
    +ownForces() Vector3D
    +onGroundContact(double verticalSpeed)
  }
  class PointMass

  class Force {
    <<interface>>
    +compute(PhysicsBody body) Vector3D
  }
  class Gravity {
    +Gravity(double acceleration)
  }
  class QuadraticDrag {
    +QuadraticDrag(double coefficient, WindField wind)
  }
  class AtmosphericDrag {
    +AtmosphericDrag(Atmosphere atmosphere, WindField wind)
  }

  class WindField {
    <<interface>>
    +airVelocityAt(Vector3D position) Vector3D
  }
  class NoWind
  class ConstantWind {
    <<record>>
    +from(Compass from, double speed) ConstantWind$
  }
  class GustyWind {
    +GustyWind(Vector3D base, double horizontalIntensity, double verticalIntensity, double timeScale, long seed, SimulationClock clock)
  }
  class Compass {
    <<enumeration>>
    NORTH
    EAST
    SOUTH
    WEST
  }

  class Atmosphere {
    <<interface>>
    +densityAt(double altitude) double
  }
  class StandardAtmosphere
  class UniformAtmosphere
  class DragArea {
    <<record>>
    +horizontal() double
    +vertical() double
  }

  class SimulationClock {
    <<interface>>
    +now() double
  }
  class StepClock {
    +advance()
    +reset()
    +getStepCount() long
  }
  class PhysicsConstants {
    +GRAVITY double$
    +TIME_STEP double$
  }

  PhysicsEngine <|.. OwnPhysicsEngine
  PhysicsEngine <|.. GroundContactEngine
  GroundContactEngine o-- PhysicsEngine : wraps
  OwnPhysicsEngine o-- PhysicsBody
  OwnPhysicsEngine o-- Force
  PhysicsBody <|.. PointMass
  PhysicsBody --> DragArea
  Force <|.. Gravity
  Force <|.. QuadraticDrag
  Force <|.. AtmosphericDrag
  QuadraticDrag --> WindField
  AtmosphericDrag --> WindField
  AtmosphericDrag --> Atmosphere
  WindField <|.. NoWind
  WindField <|.. ConstantWind
  WindField <|.. GustyWind
  ConstantWind ..> Compass
  GustyWind --> SimulationClock
  Atmosphere <|.. StandardAtmosphere
  Atmosphere <|.. UniformAtmosphere
  SimulationClock <|.. StepClock
```

`Compass` also has the four in-between directions, such as `NORTH_EAST`. Drones are physics
bodies too; see [drones.md](drones.md).
