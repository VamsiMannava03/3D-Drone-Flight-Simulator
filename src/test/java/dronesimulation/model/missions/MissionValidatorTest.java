package dronesimulation.model.missions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.DroneBuilder;
import dronesimulation.model.drones.DroneType;
import dronesimulation.model.drones.Payload;
import dronesimulation.model.missions.MissionValidator.Problem;
import java.util.List;
import org.junit.jupiter.api.Test;
import dronesimulation.model.drones.ExactWeight;

/**
 * Tests for {@link MissionValidator}.
 */
public class MissionValidatorTest {

  private final Drone drone = new DroneBuilder(DroneType.QUADCOPTER, "q").build();

  private static MissionPlan plan(MissionStep... steps) {
    return new MissionPlan(List.of(steps));
  }

  private static List<Integer> indices(List<Problem> problems) {
    return problems.stream().map(Problem::index).toList();
  }

  @Test
  public void acceptsAValidMission() {
    drone.attachPayload(new Payload(0.5));
    MissionPlan plan = plan(new TakeOffStep(15), new GoToStep(new Vector3D(10, 0, 15)),
        new DropPayloadStep(), new HoverStep(10), new LandStep(), new TakeOffStep(5),
        new LandStep());
    assertTrue(MissionValidator.validate(plan, drone).isEmpty());
  }

  @Test
  public void flagsStepsBeforeTakeOff() {
    List<Problem> problems =
        MissionValidator.validate(plan(new GoToStep(Vector3D.UP), new TakeOffStep(5)), drone);
    assertEquals(List.of(0), indices(problems));
    assertEquals("GoToStep: the drone must take off first", problems.get(0).message());
  }

  @Test
  public void flagsTakingOffTwice() {
    List<Problem> problems =
        MissionValidator.validate(plan(new TakeOffStep(5), new TakeOffStep(10)), drone);
    assertEquals(List.of(1), indices(problems));
  }

  @Test
  public void flagsStepsAfterLandingUntilTheNextTakeOff() {
    MissionPlan plan = plan(new TakeOffStep(5), new LandStep(), new HoverStep(1));
    assertEquals(List.of(2), indices(MissionValidator.validate(plan, drone)));
  }

  @Test
  public void flagsDropsTheDroneCannotDo() {
    drone.attachPayload(new Payload(0.5));
    MissionPlan twice = plan(new TakeOffStep(5), new DropPayloadStep(), new DropPayloadStep());
    assertEquals(List.of(2), indices(MissionValidator.validate(twice, drone)));
    Drone empty = new DroneBuilder(DroneType.QUADCOPTER, "e").build();
    MissionPlan none = plan(new TakeOffStep(5), new DropPayloadStep());
    assertEquals(List.of(1), indices(MissionValidator.validate(none, empty)));
  }

  @Test
  public void flagsADroneTooHeavyToTakeOff() {
    drone.attachPayload(new Payload(100));
    List<Problem> problems = MissionValidator.validate(plan(new TakeOffStep(5)), drone);
    assertEquals("TakeOffStep: the drone is too heavy to lift: it needs more than 995.7 N of"
        + " thrust, has 30.0 N", problems.get(0).message());
  }

  @Test
  public void flagsATakeOffWithAnEmptyBattery() {
    Drone empty = new DroneBuilder(DroneType.QUADCOPTER, "e").battery(1, 300).build();
    empty.takeOff();
    empty.setThrottle(1);
    empty.update(20);
    empty.climbComplete();
    empty.onGroundContact(0.5);
    List<Problem> problems = MissionValidator.validate(plan(new TakeOffStep(5)), empty);
    assertEquals(List.of(new Problem(0, "TakeOffStep: the battery is empty")), problems);
  }

  @Test
  public void startsFromTheDronesCurrentState() {
    drone.takeOff();
    drone.climbComplete();
    assertTrue(MissionValidator.validate(plan(new GoToStep(Vector3D.UP)), drone).isEmpty());
    assertEquals(List.of(0),
        indices(MissionValidator.validate(plan(new TakeOffStep(5)), drone)));
  }

  @Test
  public void aCrashedDroneCanFlyNothing() {
    drone.crash();
    List<Problem> problems = MissionValidator.validate(plan(new TakeOffStep(5)), drone);
    assertEquals(List.of(new Problem(0, "The drone has crashed")), problems);
  }

  @Test
  public void namesAMissingPayload() {
    List<Problem> problems =
        MissionValidator.validate(plan(new TakeOffStep(5), new DropPayloadStep()), drone);
    assertEquals("DropPayloadStep: the drone has no payload to drop", problems.get(0).message());
  }

  @Test
  public void followsTheWeightThroughThePlan() {
    drone.attachPayload(new Payload(100));
    MissionPlan plan = plan(new TakeOffStep(5), new DropPayloadStep(), new LandStep(),
        new TakeOffStep(5));
    assertEquals(List.of(0), indices(MissionValidator.validate(plan, drone)));
  }

  @Test
  public void aLandingDroneMustFinishFirst() {
    drone.takeOff();
    drone.climbComplete();
    drone.land();
    for (MissionPlan plan : List.of(plan(new HoverStep(1), new LandStep()),
        plan(new TakeOffStep(10)), plan(new LandStep()))) {
      assertEquals(List.of(new Problem(0, "The drone is landing")),
          MissionValidator.validate(plan, drone));
    }
  }

  @Test
  public void reportsStepsTheDroneCannotDo() {
    MissionStep never = new CountingStep(1) {
      @Override
      public boolean isValidFor(Drone d) {
        return false;
      }
    };
    List<Problem> problems = MissionValidator.validate(plan(new TakeOffStep(5), never), drone);
    assertEquals(1, problems.get(0).index());
    assertTrue(problems.get(0).message().endsWith(": this drone cannot do this step"));
  }

  @Test
  public void rejectsNullArguments() {
    MissionPlan plan = plan(new TakeOffStep(5));
    assertThrows(NullPointerException.class, () -> MissionValidator.validate(null, drone));
    assertThrows(NullPointerException.class, () -> MissionValidator.validate(plan, null));
  }

  @Test
  public void flagsATakeOffWhenTheDroneWeighsExactlyItsThrust() {
    MissionPlan plan = new MissionPlan(List.of(new TakeOffStep(5)));
    assertEquals(1, MissionValidator.validate(plan, ExactWeight.quadAsHeavyAsItsThrust()).size());
  }
}
