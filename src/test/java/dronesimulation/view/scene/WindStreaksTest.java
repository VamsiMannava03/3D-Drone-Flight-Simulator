package dronesimulation.view.scene;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Tests for {@link WindStreaks}. */
public class WindStreaksTest {

  private static final double[] ORIGIN = {0, 0, 0};
  private static final Vector3D EAST_5 = new Vector3D(5, 0, 0);

  private static void inBox(double[] s, double[] centre) {
    assertTrue(s[0] >= centre[0] - WindStreaks.HALF_WIDTH
        && s[0] < centre[0] + WindStreaks.HALF_WIDTH);
    assertTrue(s[1] >= centre[1] - WindStreaks.HALF_WIDTH
        && s[1] < centre[1] + WindStreaks.HALF_WIDTH);
    assertTrue(s[2] >= WindStreaks.LOW && s[2] < WindStreaks.HIGH);
  }

  @Test
  public void theSpecksFillTheBoxAroundTheCentre() {
    double[] centre = {100, -50, 7};
    for (double[] s : new WindStreaks(centre, 1).specks()) {
      inBox(s, centre);
    }
  }

  @Test
  public void theSameSeedScattersTheSame() {
    assertArrayEquals(new WindStreaks(ORIGIN, 3).specks(), new WindStreaks(ORIGIN, 3).specks());
  }

  @Test
  public void theSpecksStartAtDifferentPointsOfTheirLives() {
    Set<Double> ages = new HashSet<>();
    for (double a : new WindStreaks(ORIGIN, 3).ages()) {
      assertTrue(a >= 0 && a < 1);
      ages.add(a);
    }
    assertEquals(WindStreaks.COUNT, ages.size());
  }

  @Test
  public void alongTheWindTheSpecksMoveExactlyWithIt() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    double[] lives = streaks.ages();
    double[][] before = streaks.specks();
    streaks.advance(new Vector3D(0, 2, 0.5), 0.1, 10, ORIGIN);
    double[][] after = streaks.specks();
    int checked = 0;
    for (int i = 0; i < WindStreaks.COUNT; i++) {
      boolean reborn = streaks.ages()[i] < lives[i];
      boolean wrapped = before[i][1] + 0.2 >= WindStreaks.HALF_WIDTH
          || before[i][2] + 0.05 >= WindStreaks.HIGH;
      if (!reborn && !wrapped) {
        assertEquals(before[i][1] + 0.2, after[i][1], 1e-9);
        assertEquals(before[i][2] + 0.05, after[i][2], 1e-9);
        checked++;
      }
    }
    assertTrue(checked > WindStreaks.COUNT / 2);
  }

  @Test
  public void acrossTheWindTheSpecksSwayEachInTheirOwnWay() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    double[][] before = streaks.specks();
    double[] ages = streaks.ages();
    streaks.advance(new Vector3D(0, 5, 0), 0.5, 3, ORIGIN);
    double[][] after = streaks.specks();
    Set<Long> sways = new HashSet<>();
    for (int i = 0; i < WindStreaks.COUNT; i++) {
      if (streaks.ages()[i] < ages[i]) {
        continue; // started again elsewhere
      }
      double sway = after[i][0] - before[i][0];
      if (Math.abs(sway) > WindStreaks.HALF_WIDTH) {
        continue; // swayed out of the box and wrapped round to the other side
      }
      // the sway's speed is at most SWAY times the wind speed
      assertTrue(Math.abs(sway) <= WindStreaks.SWAY * 5 * 0.5 + 1e-9);
      sways.add(Math.round(sway * 1e6));
    }
    assertTrue(sways.size() > WindStreaks.COUNT / 2);
  }

  @Test
  public void nothingMovesWhenNoTimePassesOrTimeGoesBack() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    double[][] before = streaks.specks();
    double[] ages = streaks.ages();
    streaks.advance(EAST_5, 0, 1, ORIGIN);
    streaks.advance(EAST_5, -3, 1, ORIGIN);
    streaks.advance(EAST_5, Double.NaN, 1, ORIGIN);
    assertArrayEquals(before, streaks.specks());
    assertArrayEquals(ages, streaks.ages());
  }

  @Test
  public void aSpeckThatHasLivedItsLifeStartsAgainSomewhereInTheBox() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    double[] centre = {500, 500, 0};
    for (int i = 0; i < 70; i++) {
      streaks.advance(Vector3D.ZERO, 0.1, i * 0.1, centre);
    }
    for (double a : streaks.ages()) {
      assertTrue(a >= 0 && a < 1);
    }
    for (double[] s : streaks.specks()) {
      inBox(s, centre);
    }
  }

  @Test
  public void aSpeckBlownOutOfTheBoxComesBackOnTheOtherSide() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    streaks.advance(new Vector3D(40, -40, 30), 1, 1, ORIGIN);
    for (double[] s : streaks.specks()) {
      inBox(s, ORIGIN);
    }
  }

  @Test
  public void wrapPutsAValueIntoTheSpanAndKeepsOneInsideExactly() {
    assertEquals(3, WindStreaks.wrap(3, 0, 10), 1e-12);
    assertEquals(3, WindStreaks.wrap(13, 0, 10), 1e-12);
    assertEquals(7, WindStreaks.wrap(-3, 0, 10), 1e-12);
    assertEquals(0, WindStreaks.wrap(10, 0, 10), 1e-12);
    assertEquals(12, WindStreaks.wrap(2, 5, 10), 1e-12);
    double inside = 36.883178178315355;
    assertEquals(inside, WindStreaks.wrap(inside, -80, 160));
  }

  @Test
  public void strengthGrowsInAndFadesOut() {
    assertEquals(0, WindStreaks.strength(0, 4), 1e-12);
    assertEquals(1, WindStreaks.strength(2, 4), 1e-12);
    assertEquals(0, WindStreaks.strength(4, 4), 1e-12);
    assertEquals(0, WindStreaks.strength(9, 4), 1e-12);
    assertTrue(WindStreaks.strength(1, 4) > 0.5 && WindStreaks.strength(1, 4) < 1);
  }

  @Test
  public void calmAirHasNoStreaks() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    assertEquals(List.of(), streaks.streaks(Vector3D.ZERO, 1));
    MeshBuilder mesh = new MeshBuilder();
    streaks.draw(mesh, Vector3D.ZERO, 1, 0.2);
    assertEquals(0, mesh.toArray().length);
  }

  @Test
  public void aStreakStartsAtItsSpeckAndTrailsBackUpwind() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    List<List<double[]>> lines = streaks.streaks(EAST_5, 2);
    double[][] specks = streaks.specks();
    assertEquals(WindStreaks.COUNT, lines.size());
    Set<Long> lengths = new HashSet<>();
    for (int i = 0; i < WindStreaks.COUNT; i++) {
      List<double[]> points = lines.get(i);
      assertEquals(WindStreaks.PIECES + 1, points.size());
      assertArrayEquals(specks[i], points.get(0), 1e-12);
      for (int k = 1; k < points.size(); k++) {
        assertTrue(points.get(k)[0] < points.get(k - 1)[0]);
      }
      double length = specks[i][0] - points.get(WindStreaks.PIECES)[0];
      assertTrue(length >= 5 * WindStreaks.TAIL_SECONDS * 0.5
          && length <= 5 * WindStreaks.TAIL_SECONDS * 1.5);
      lengths.add(Math.round(length * 1000));
    }
    assertTrue(lengths.size() > WindStreaks.COUNT / 2);
  }

  @Test
  public void aStreakCurvesWithItsSway() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    int curved = 0;
    for (List<double[]> points : streaks.streaks(EAST_5, 2)) {
      if (Math.abs(points.get(WindStreaks.PIECES)[1] - points.get(0)[1]) > 0.05) {
        curved++;
      }
    }
    assertTrue(curved > WindStreaks.COUNT / 2);
  }

  @Test
  public void gentleAirStillDrawsAShortStreak() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    for (List<double[]> points : streaks.streaks(new Vector3D(0, 0.1, 0), 0)) {
      assertTrue(points.get(0)[1] - points.get(WindStreaks.PIECES)[1]
          >= WindStreaks.MIN_TAIL - 1e-9);
    }
  }

  @Test
  public void drawingAddsTaperedRibbonsAndSkipsSpecksThatHaveFaded() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    MeshBuilder one = new MeshBuilder();
    Lines.segment(one, new double[] {0, 0, 0}, new double[] {1, 0, 0}, 0.2);
    MeshBuilder all = new MeshBuilder();
    streaks.draw(all, EAST_5, 2, 0.2);
    int ribbons = all.toArray().length / one.toArray().length;
    assertTrue(ribbons > 0 && ribbons <= WindStreaks.COUNT * WindStreaks.PIECES);
    assertEquals(0, all.toArray().length % one.toArray().length);
    assertNotEquals(0, ribbons);
  }
}
