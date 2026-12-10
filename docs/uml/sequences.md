# Sequence Diagrams

## One simulation step

This is `SimulationEngine.step()` as it is in PR #31. Every step is 0.01 s. Controllers decide
for every active drone first, then the drones apply their commands, so the order of the drones
in the scenario does not change the result.

```mermaid
sequenceDiagram
  participant Engine as SimulationEngine
  participant Ctrl as FlightController
  participant Drone
  participant Physics as GroundContactEngine
  participant Own as OwnPhysicsEngine
  participant Clock as StepClock

  loop each active drone
    Engine->>Ctrl: decide(drone, dt)
    Ctrl-->>Engine: ControlCommand
  end
  loop each active drone
    Engine->>Drone: setThrottle(throttle)
    Engine->>Drone: setThrustDirection(direction)
    Engine->>Drone: update(dt)
    Note right of Drone: drains the battery and may publish LOW_BATTERY
  end
  Engine->>Physics: step(dt)
  Physics->>Own: step(dt)
  Note right of Own: forces, then new velocity, then new position
  loop each body at or below the ground
    Physics->>Drone: onGroundContact(verticalSpeed)
    Note right of Drone: lands, or crashes above 3 m/s
  end
  Engine->>Clock: advance()
```

## Planned step with missions and events

This is the agreed order once the engine and the world classes are wired together. It is not
in the code yet: the engine in PR #31 does not call the event bus, the mission runners or the
world checks. The world checks run after physics, so they see where the drones really are, and
events are delivered once, at the end.

```mermaid
sequenceDiagram
  participant Engine as SimulationEngine
  participant Bus as EventBus
  participant Runner as MissionRunner
  participant Drone
  participant Physics as PhysicsEngine
  participant Detector as CollisionDetector
  participant Monitor as NoFlyZoneMonitor

  Engine->>Bus: setTime(t)
  loop each drone with a mission
    Engine->>Runner: update(dt)
    Runner->>Bus: publish MISSION_STEP_DONE when a step ends
  end
  loop each active drone
    Engine->>Runner: getController()
    Engine->>Drone: apply the controller's command and update(dt)
    Drone->>Bus: publish LOW_BATTERY, LANDED and other drone events
  end
  Engine->>Physics: step(dt)
  Engine->>Detector: check(drones)
  Detector->>Bus: publish COLLISION
  Engine->>Monitor: check(drones)
  Monitor->>Bus: publish ZONE_ENTERED or ZONE_EXITED
  Engine->>Bus: deliver()
  Note over Bus: every listener gets this step's events in the order they were published
```

## Low battery and return home

The drone's battery drops below 20 percent during a step. The policy hears about it when the
bus delivers at the end of that step, and diverts the drone's mission.

```mermaid
sequenceDiagram
  participant Drone
  participant Bus as EventBus
  participant Policy as ReturnHomePolicy
  participant Runner as MissionRunner
  participant Ctrl as ReturnToHomeController
  participant Log as Event log

  Drone->>Bus: publish(LOW_BATTERY, "q1", "19.9%")
  Note over Bus: queued until the end of the step
  Bus->>Policy: onEvent(LOW_BATTERY q1)
  Bus->>Log: onEvent(LOW_BATTERY q1)
  alt q1 is watched, taking off or flying, and not already going home
    Policy->>Runner: divert(one step that flies home with a ReturnToHomeController)
    Policy->>Bus: publish(RETURN_HOME, "q1", "to (0.0, 0.0)")
    Note over Bus: published during delivery, so it goes out at the end of the next step
  else otherwise
    Note over Policy: does nothing
  end

  loop each later step until q1 has landed at home
    Runner->>Ctrl: decide(q1, dt)
    Note over Ctrl: climb to the safe height, fly over home, come straight down
  end
  Drone->>Bus: publish(LANDED, "q1", "")
  Bus->>Policy: onEvent(LANDED q1)
  Note over Policy: q1 can be sent home again on a later flight
```

## Collision

After physics has moved the drones, the detector finds every hit first and only then crashes
the drones, so the order of the drones in the list does not change who crashes.

```mermaid
sequenceDiagram
  participant Engine as SimulationEngine
  participant Detector as CollisionDetector
  participant Field as ObstacleField
  participant Drone as Drone q1
  participant Bus as EventBus

  Engine->>Detector: check([q1, q2])
  loop each active drone
    Detector->>Field: getObstacles()
    Field-->>Detector: obstacles
    Note over Detector: q1 is within its radius of building b3
  end
  loop each pair of drones, one at least active
    Note over Detector: hit when the distance is at most the two radii added
  end
  loop each drone that was hit
    Detector->>Bus: publish(COLLISION, "q1", "hit obstacle b3")
    Detector->>Drone: crash()
    Drone->>Bus: publish(CRASHED, "q1", "")
  end
  Detector-->>Engine: ["q1"]
```
