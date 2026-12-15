package dronesimulation.view.panel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dronesimulation.model.Vector3D;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.view.panel.WindEffect.Relation;
import org.junit.jupiter.api.Test;

/** Tests for {@link WindEffect}. */
public class WindEffectTest {

  private static final double EPS = 1e-9;

  private static DroneSnapshot drone(String type, boolean active, boolean crashed,
      Vector3D velocity, Vector3D thrust, Vector3D wind) {
    return new DroneSnapshot("d1", type, "FLYING", active, crashed, new Vector3D(0, 0, 10),
        velocity, thrust, 0.5, 1, 0.3, 1.5, Vector3D.ZERO, null, "", 30, 50, 0, wind);
  }

  private static DroneSnapshot quad(Vector3D velocity, Vector3D thrust, Vector3D wind) {
    return drone("Quadcopter", true, false, velocity, thrust, wind);
  }

  @Test
  public void readsTheWindSpeedAcrossTheGround() {
    assertEquals(5, WindEffect.speed(quad(Vector3D.ZERO, Vector3D.UP, new Vector3D(3, 4, 9))),
        EPS);
  }

  @Test
  public void tellsHowTheWindMeetsTheDronesWay() {
    Vector3D east = new Vector3D(5, 0, 0);
    Vector3D westWind = new Vector3D(-8, 0, 0); // blows toward the west
    assertEquals(Relation.HEADWIND, WindEffect.relation(quad(east, Vector3D.UP, westWind)));
    assertEquals(Relation.TAILWIND,
        WindEffect.relation(quad(east, Vector3D.UP, new Vector3D(8, 0, 0))));
    assertEquals(Relation.CROSSWIND,
        WindEffect.relation(quad(east, Vector3D.UP, new Vector3D(0, 8, 0))));
    assertEquals(Relation.NONE, WindEffect.relation(quad(Vector3D.ZERO, Vector3D.UP, westWind)),
        "holding still it has no way to meet");
    assertEquals(Relation.NONE, WindEffect.relation(quad(east, Vector3D.UP, Vector3D.ZERO)));
    assertEquals("headwind", Relation.HEADWIND.text());
    assertEquals("", Relation.NONE.text());
  }

  @Test
  public void measuresTheLeanFromTheThrust() {
    assertEquals(0, WindEffect.lean(quad(Vector3D.ZERO, new Vector3D(0, 0, 15), Vector3D.ZERO)),
        EPS);
    assertEquals(45, WindEffect.lean(quad(Vector3D.ZERO, new Vector3D(10, 0, 10),
        Vector3D.ZERO)), EPS);
    assertEquals(0, WindEffect.lean(quad(Vector3D.ZERO, Vector3D.ZERO, Vector3D.ZERO)),
        "no thrust, no lean");
    assertEquals(0, WindEffect.lean(drone("Quadcopter", false, true, Vector3D.ZERO,
        new Vector3D(10, 0, 10), Vector3D.ZERO)));
    assertEquals(0, WindEffect.lean(drone("FixedWing", true, false, Vector3D.ZERO,
        new Vector3D(10, 0, 0), Vector3D.ZERO)), "a plane's thrust points forward");
  }

  @Test
  public void theCardLineNamesTheWindItsWayAndTheLean() {
    Vector3D lean = new Vector3D(Math.tan(Math.toRadians(14)) * 15, 0, 15);
    assertEquals("wind 8.0 m/s from E  ·  headwind  ·  leans 14°",
        WindEffect.line(quad(new Vector3D(5, 0, 0), lean, new Vector3D(-8, 0, 0))));
    assertEquals("wind 5.0 m/s from NW  ·  leans 0°",
        WindEffect.line(quad(Vector3D.ZERO, Vector3D.UP, new Vector3D(3.5355, -3.5355, 0))));
    assertEquals("wind 5.0 m/s from W  ·  tailwind", WindEffect.line(drone("FixedWing", true,
        false, new Vector3D(15, 0, 0), new Vector3D(5, 0, 0), new Vector3D(5, 0, 0))));
    assertEquals("wind 5.0 m/s from W", WindEffect.line(drone("Quadcopter", false, false,
        Vector3D.ZERO, Vector3D.ZERO, new Vector3D(5, 0, 0))), "on the ground it does not lean");
    assertEquals("calm air", WindEffect.line(quad(Vector3D.ZERO, Vector3D.UP,
        new Vector3D(0.1, 0, 0))));
  }

  @Test
  public void aSnapshotNeedsAWindAndTheOlderFormIsCalm() {
    assertThrows(NullPointerException.class, () -> quad(Vector3D.ZERO, Vector3D.UP, null));
    DroneSnapshot old = new DroneSnapshot("d1", "Quadcopter", "FLYING", true, false,
        Vector3D.ZERO, Vector3D.ZERO, Vector3D.UP, 0.5, 1, 0.3, 1.5, Vector3D.ZERO, null, "", 30,
        50, 0);
    assertEquals(Vector3D.ZERO, old.wind());
  }
}
