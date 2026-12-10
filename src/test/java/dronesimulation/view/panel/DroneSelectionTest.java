package dronesimulation.view.panel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link DroneSelection}. */
public class DroneSelectionTest {

  @Test
  public void startsWithNothingSelected() {
    assertNull(new DroneSelection().get());
  }

  @Test
  public void tellsListenersOnlyAboutChanges() {
    DroneSelection selection = new DroneSelection();
    List<String> heard = new ArrayList<>();
    selection.onChange(heard::add);
    selection.set("q1");
    selection.set("q1");
    selection.set(null);
    assertEquals(java.util.Arrays.asList("q1", null), heard);
    assertNull(selection.get());
  }

  @Test
  public void aListenerMayAddAnotherWhileBeingTold() {
    DroneSelection selection = new DroneSelection();
    List<String> heard = new ArrayList<>();
    selection.onChange(id -> selection.onChange(heard::add));
    selection.set("q1");
    selection.set("q2");
    assertEquals(List.of("q2"), heard);
    assertEquals("q2", selection.get());
  }

  @Test
  public void rejectsANullListener() {
    assertThrows(NullPointerException.class, () -> new DroneSelection().onChange(null));
  }
}
