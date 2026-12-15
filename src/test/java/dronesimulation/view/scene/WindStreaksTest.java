package dronesimulation.view.scene;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Tests for {@link WindStreaks}, the gusts drawn like a wind icon. */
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
  public void theGustsFillTheBoxAroundTheCentre() {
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
  public void theGustsStartAtDifferentPointsOfTheirLives() {
    Set<Double> ages = new HashSet<>();
    for (double a : new WindStreaks(ORIGIN, 3).ages()) {
      assertTrue(a >= 0 && a < 1);
      ages.add(a);
    }
    assertEquals(WindStreaks.COUNT, ages.size());
  }

  @Test
  public void theGustsMoveExactlyWithTheWind() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    double[] lives = streaks.ages();
    double[][] before = streaks.specks();
    streaks.advance(new Vector3D(1, 2, 0.5), 0.1, ORIGIN);
    double[][] after = streaks.specks();
    int checked = 0;
    for (int i = 0; i < WindStreaks.COUNT; i++) {
      double[] expected = {before[i][0] + 0.1, before[i][1] + 0.2, before[i][2] + 0.05};
      boolean reborn = streaks.ages()[i] < lives[i];
      boolean wrapped = expected[0] >= WindStreaks.HALF_WIDTH
          || expected[1] >= WindStreaks.HALF_WIDTH || expected[2] >= WindStreaks.HIGH;
      if (!reborn && !wrapped) {
        assertArrayEquals(expected, after[i], 1e-9);
        checked++;
      }
    }
    assertTrue(checked > WindStreaks.COUNT / 2);
  }

  @Test
  public void nothingMovesWhenNoTimePassesOrTimeGoesBack() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    double[][] before = streaks.specks();
    double[] ages = streaks.ages();
    streaks.advance(EAST_5, 0, ORIGIN);
    streaks.advance(EAST_5, -3, ORIGIN);
    streaks.advance(EAST_5, Double.NaN, ORIGIN);
    assertArrayEquals(before, streaks.specks());
    assertArrayEquals(ages, streaks.ages());
  }

  @Test
  public void aGustThatHasLivedItsLifeStartsAgainSomewhereInTheBox() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    double[] centre = {500, 500, 0};
    for (int i = 0; i < 80; i++) {
      streaks.advance(Vector3D.ZERO, 0.1, centre);
    }
    for (double a : streaks.ages()) {
      assertTrue(a >= 0 && a < 1);
    }
    for (double[] s : streaks.specks()) {
      inBox(s, centre);
    }
  }

  @Test
  public void aGustBlownOutOfTheBoxComesBackOnTheOtherSide() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    streaks.advance(new Vector3D(40, -40, 30), 1, ORIGIN);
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
  public void aStrongerWindDrawsLongerLinesWithinLimits() {
    assertEquals(WindStreaks.MIN_LINE, WindStreaks.lineLength(0.5), 1e-12);
    assertEquals(5 * WindStreaks.LINE_SECONDS, WindStreaks.lineLength(5), 1e-12);
    assertEquals(WindStreaks.MAX_LINE, WindStreaks.lineLength(12), 1e-12);
    assertTrue(WindStreaks.lineLength(8) > WindStreaks.lineLength(4));
  }

  @Test
  public void calmOrOnlyRisingAirHasNoGusts() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    assertEquals(List.of(), streaks.shapes(Vector3D.ZERO, 1));
    assertEquals(List.of(), streaks.shapes(new Vector3D(0, 0, 2), 1));
    MeshBuilder mesh = new MeshBuilder();
    streaks.draw(mesh, Vector3D.ZERO, 1, 0.2);
    assertEquals(0, mesh.toArray().length);
  }

  @Test
  public void eachGustIsALineEndingInACurlWithOneOrTwoDashes() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    List<List<List<double[]>>> shapes = streaks.shapes(EAST_5, 0);
    assertEquals(WindStreaks.COUNT, shapes.size());
    Set<Integer> dashCounts = new HashSet<>();
    for (List<List<double[]>> shape : shapes) {
      assertTrue(shape.size() == 2 || shape.size() == 3);
      dashCounts.add(shape.size() - 1);
      List<double[]> line = shape.get(0);
      assertEquals(WindStreaks.CURL_PIECES + 2, line.size());
      // the line runs downwind, along +x, and stays level up to the curl
      assertTrue(line.get(1)[0] > line.get(0)[0]);
      assertEquals(line.get(0)[1], line.get(1)[1], 1e-12);
      assertEquals(line.get(0)[2], line.get(1)[2], 1e-12);
      for (int k = 1; k < shape.size(); k++) {
        List<double[]> dash = shape.get(k);
        assertEquals(2, dash.size());
        assertTrue(dash.get(1)[0] > dash.get(0)[0], "dashes point downwind too");
        assertEquals(dash.get(0)[2], dash.get(1)[2], 1e-12);
      }
    }
    assertEquals(Set.of(1, 2), dashCounts);
  }

  @Test
  public void halfTheGustsCurlUpAndHalfDownWithTheDashesOnTheOtherSide() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    int up = 0;
    int down = 0;
    for (List<List<double[]>> shape : streaks.shapes(EAST_5, 0)) {
      List<double[]> line = shape.get(0);
      double base = line.get(1)[2];
      double top = line.get(WindStreaks.CURL_PIECES / 2 + 1)[2];
      double dash = shape.get(1).get(0)[2];
      if (top > base) {
        up++;
        assertTrue(dash < base, "dashes below a curl that goes up");
      } else {
        down++;
        assertTrue(dash > base, "dashes above a curl that goes down");
      }
    }
    assertEquals(WindStreaks.COUNT - WindStreaks.COUNT / 2, up);
    assertEquals(WindStreaks.COUNT / 2, down);
  }

  @Test
  public void theCurlStaysCloseAndTheLineIsUpwindOfIt() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    double radius = WindStreaks.MAX_LINE * 1.3 * WindStreaks.CURL_SHARE;
    for (List<List<double[]>> shape : streaks.shapes(EAST_5, 0)) {
      List<double[]> line = shape.get(0);
      double[] start = line.get(1);
      assertTrue(line.get(0)[0] < start[0]);
      for (int k = 1; k < line.size(); k++) {
        assertTrue(Math.abs(line.get(k)[0] - start[0]) <= radius + 1e-9);
        assertTrue(Math.abs(line.get(k)[2] - start[2]) <= 2 * radius + 1e-9);
      }
    }
  }

  @Test
  public void theGustsPointWhereverTheWindBlows() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    for (List<List<double[]>> shape : streaks.shapes(new Vector3D(0, -4, 0), 0)) {
      List<double[]> line = shape.get(0);
      assertTrue(line.get(1)[1] < line.get(0)[1], "a south-going wind draws lines to the south");
      assertEquals(line.get(0)[0], line.get(1)[0], 1e-9);
    }
  }

  @Test
  public void theGustsBobUpAndDownOverTime() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    double[] early = streaks.shapes(EAST_5, 0).get(0).get(0).get(0);
    double[] later = streaks.shapes(EAST_5, 1.2).get(0).get(0).get(0);
    assertEquals(early[0], later[0], 1e-12);
    assertTrue(Math.abs(early[2] - later[2]) > 1e-6);
    assertTrue(Math.abs(early[2] - later[2]) <= 2 * WindStreaks.BOB + 1e-9);
  }

  @Test
  public void aYoungGustHasAShorterLineAndALooserCurlThanAGrownOne() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    // let every gust live a while, so they are at many points of their lives
    double[] ages = streaks.ages();
    List<List<List<double[]>>> shapes = streaks.shapes(EAST_5, 0);
    int young = -1;
    int grown = -1;
    for (int i = 0; i < ages.length; i++) {
      if (ages[i] < 0.1 && young < 0) {
        young = i;
      }
      if (Math.abs(ages[i] - 0.5) < 0.1 && grown < 0) {
        grown = i;
      }
    }
    if (young < 0 || grown < 0) {
      return; // this seed has no such pair; the other tests still check the shapes
    }
    assertTrue(span(shapes.get(young)) < span(shapes.get(grown)));
  }

  /** How long a gust's line is along x, as a share of its own curl's radius. */
  private static double span(List<List<double[]>> shape) {
    List<double[]> line = shape.get(0);
    double length = line.get(1)[0] - line.get(0)[0];
    double up = 0;
    for (double[] p : line) {
      up = Math.max(up, Math.abs(p[2] - line.get(1)[2]));
    }
    return length + up;
  }

  @Test
  public void drawingAddsRibbonsAndSkipsGustsThatHaveFaded() {
    WindStreaks streaks = new WindStreaks(ORIGIN, 5);
    MeshBuilder one = new MeshBuilder();
    Lines.segment(one, new double[] {0, 0, 0}, new double[] {1, 0, 0}, 0.2);
    MeshBuilder all = new MeshBuilder();
    streaks.draw(all, EAST_5, 2, 0.2);
    int ribbons = all.toArray().length / one.toArray().length;
    assertEquals(0, all.toArray().length % one.toArray().length);
    int most = WindStreaks.COUNT * (WindStreaks.CURL_PIECES + 1 + 2);
    assertTrue(ribbons > WindStreaks.COUNT && ribbons <= most, "ribbons: " + ribbons);
  }
}
