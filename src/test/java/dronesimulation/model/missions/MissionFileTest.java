package dronesimulation.model.missions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Payload;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests for {@link MissionFile}.
 */
public class MissionFileTest {

  private static final String TEXT = """
      # delivery
      takeoff 15

      goto 10 -2.5 15
      drop
        hover 10
      land
      """;

  @Test
  public void parsesEveryStep() {
    List<MissionStep> steps = MissionFile.parse(TEXT).steps();
    assertEquals(5, steps.size());
    assertEquals(15, assertInstanceOf(TakeOffStep.class, steps.get(0)).getAltitude(), 0);
    assertEquals(new Vector3D(10, -2.5, 15),
        assertInstanceOf(GoToStep.class, steps.get(1)).getTarget());
    assertInstanceOf(DropPayloadStep.class, steps.get(2));
    assertEquals(10, assertInstanceOf(HoverStep.class, steps.get(3)).getDuration(), 0);
    assertInstanceOf(LandStep.class, steps.get(4));
  }

  @Test
  public void acceptsInlineCommentsAByteOrderMarkAndAnyCase() {
    List<MissionStep> steps =
        MissionFile.parse("\uFEFFTakeOff 5   # climb\r\nLAND # down\r\n").steps();
    assertEquals(5, ((TakeOffStep) steps.get(0)).getAltitude(), 0);
    assertInstanceOf(LandStep.class, steps.get(1));
  }

  @Test
  public void treatsUnicodeSpacesAsSpaces() {
    assertEquals(15, ((TakeOffStep) MissionFile.parse("\u2003takeoff\u200315\u2003").steps()
        .get(0)).getAltitude(), 0);
  }

  @Test
  public void acceptsOnlyPlainDecimals() {
    assertEquals(10, ((TakeOffStep) MissionFile.parse("takeoff 1e1").steps().get(0))
        .getAltitude(), 0);
    assertError("Line 1: '0x1p3' is not a number", "takeoff 0x1p3");
    assertError("Line 1: '5d' is not a number", "takeoff 5d");
    assertError("Line 1: 'NaN' is not a number", "takeoff NaN");
  }

  @Test
  public void formatReadsBackTheSameSteps() {
    MissionPlan plan = new MissionPlan(List.of(new PickUpPayloadStep(new Payload(0.75)),
        new TakeOffStep(1.5),
        new GoToStep(new Vector3D(1e-3, 2.0 / 3, 7)), new HoverStep(1.25), new DropPayloadStep(),
        new LandStep()));
    String text = MissionFile.format(plan);
    assertEquals(text, MissionFile.format(MissionFile.parse(text)));
    assertEquals(new Vector3D(1e-3, 2.0 / 3, 7),
        ((GoToStep) MissionFile.parse(text).steps().get(2)).getTarget());
  }

  @Test
  public void savesAndLoadsFiles(@TempDir Path dir) throws IOException {
    Path file = dir.resolve("mission.txt");
    MissionFile.save(MissionFile.parse(TEXT), file);
    assertEquals(MissionFile.format(MissionFile.parse(TEXT)),
        MissionFile.format(MissionFile.load(file)));
  }

  @Test
  public void namesTheBadLine() {
    assertError("Line 2: unknown step 'fly'", "takeoff 5\nfly 3\n");
    assertError("Line 1: 'goto' needs 3 number(s) but has 2", "goto 1 2");
    assertError("Line 1: 'land' needs 0 number(s) but has 1", "land 5");
    assertError("Line 1: 'ten' is not a number", "hover ten");
    assertError("Line 1: Altitude must be finite and at least 1.0 m but was -5.0", "takeoff -5");
    assertError("A mission needs at least one step", "# nothing\n\n");
  }

  @Test
  public void rejectsStepsItCannotStore() {
    MissionPlan plan = new MissionPlan(List.of(NullMissionStep.INSTANCE));
    assertThrows(IllegalArgumentException.class, () -> MissionFile.format(plan));
  }

  @Test
  public void rejectsNullArguments() {
    assertThrows(NullPointerException.class, () -> MissionFile.parse(null));
    assertThrows(NullPointerException.class, () -> MissionFile.format(null));
    assertThrows(NullPointerException.class, () -> MissionFile.load(null));
  }

  private static void assertError(String message, String text) {
    IllegalArgumentException e =
        assertThrows(IllegalArgumentException.class, () -> MissionFile.parse(text));
    assertEquals(message, e.getMessage());
  }

  @Test
  public void readsAPickUpWithItsWeight() {
    MissionStep step = MissionFile.parse("pickup 0.5").steps().get(0);
    assertEquals(new Payload(0.5), ((PickUpPayloadStep) step).getPayload());
    assertEquals("pickup 0.5\n", MissionFile.format(new MissionPlan(List.of(step))));
    assertError("Line 1: 'pickup' needs 1 number(s) but has 0", "pickup");
  }
}
