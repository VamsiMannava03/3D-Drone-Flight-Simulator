package dronesimulation.view.scene;

import static dronesimulation.view.scene.Meshes.assertWellFormed;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.controller.DemoScenario;
import dronesimulation.model.Vector3D;
import dronesimulation.model.engine.SimulationEngine;
import dronesimulation.model.obstacles.BoxObstacle;
import dronesimulation.model.obstacles.Building;
import dronesimulation.model.obstacles.Obstacle;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link TownBuilder}, and through it the street, house and garden planning of
 * {@link Neighbourhood}, {@link HousePlan} and {@link Yard}.
 */
public class TownBuilderTest {

  private static List<Obstacle> demoTown() {
    return new SimulationEngine(DemoScenario.factory(DemoScenario.DEFAULT_SEED)).snapshot()
        .obstacles();
  }

  @Test
  public void theDemoTownHasRoadsBuildingsRoofsAndGardens() {
    Map<Integer, MeshBuilder> meshes = TownBuilder.town(demoTown()).meshes();
    for (MeshBuilder mesh : meshes.values()) {
      assertWellFormed(mesh);
    }
    assertTrue(meshes.containsKey(TownBuilder.ROAD), "streets");
    assertTrue(meshes.containsKey(TownBuilder.SIDEWALK), "sidewalks");
    assertTrue(meshes.containsKey(TownBuilder.LANE_LINE), "lane lines");
    boolean roofs = false;
    for (int roof : TownBuilder.HOUSE_ROOFS) {
      roofs |= meshes.containsKey(roof);
    }
    assertTrue(roofs, "house roofs");
    assertTrue(meshes.size() > 10, "many colours, got " + meshes.size());
  }

  @Test
  public void theTownIsTheSameEveryTime() {
    Map<Integer, MeshBuilder> first = TownBuilder.town(demoTown()).meshes();
    Map<Integer, MeshBuilder> second = TownBuilder.town(demoTown()).meshes();
    assertEquals(first.keySet(), second.keySet());
    for (int colour : first.keySet()) {
      assertArrayEquals(first.get(colour).toArray(), second.get(colour).toArray());
    }
  }

  @Test
  public void aPlainBoxIsDrawnAsABlockWithNoStreets() {
    Map<Integer, MeshBuilder> meshes = TownBuilder.town(List.of(
        new BoxObstacle("crate", new Vector3D(0, 0, 0), new Vector3D(2, 2, 2)))).meshes();
    assertEquals(List.of(TownBuilder.BUILDING_COLOURS[0]), List.copyOf(meshes.keySet()));
    assertEquals(36, meshes.get(TownBuilder.BUILDING_COLOURS[0]).vertexCount());
  }

  @Test
  public void aLoneHouseGetsAStreetAndAGarden() {
    Map<Integer, MeshBuilder> meshes = TownBuilder.town(List.of(new Building("home",
        new Vector3D(0, 0, 0), new Vector3D(10, 8, 7), Building.Style.HOUSE))).meshes();
    for (MeshBuilder mesh : meshes.values()) {
      assertWellFormed(mesh);
    }
    assertTrue(meshes.size() > 3, "walls, roof, street and garden colours");
  }

  @Test
  public void noObstaclesMeansNoTown() {
    assertTrue(TownBuilder.town(List.of()).meshes().isEmpty());
  }

  @Test
  public void theLandscapeIsColouredByHeightAndPlace() {
    Map<Integer, MeshBuilder> meshes = TownBuilder.landscape(40).meshes();
    for (MeshBuilder mesh : meshes.values()) {
      assertWellFormed(mesh);
    }
    assertTrue(meshes.containsKey(TownBuilder.FIELD));
    assertTrue(meshes.containsKey(TownBuilder.TRUNK));
    assertEquals(TownBuilder.SAND,
        TownBuilder.groundColour(Landscape.riverCentreX(0), 0, -1));
    assertEquals(TownBuilder.SNOW, TownBuilder.groundColour(2500, 0, 300));
    assertEquals(TownBuilder.ROCK, TownBuilder.groundColour(2500, 0, 150));
    assertEquals(TownBuilder.GRASS, TownBuilder.groundColour(2500, 0, 20));
    assertEquals(TownBuilder.FIELD, TownBuilder.groundColour(0, 0, 0));
  }

  @Test
  public void theWaterRunsTheLengthOfTheTerrain() {
    MeshBuilder water = TownBuilder.water();
    assertWellFormed(water);
    assertArrayEquals(new double[] {-TownBuilder.TERRAIN_HALF_SIZE, TownBuilder.TERRAIN_HALF_SIZE},
        Meshes.range(water, 1), 1e-2);
  }

  @Test
  public void aFootprintScalesAUnitShapeOntoARectangle() {
    float[] at = TownBuilder.footprint(2, 4, 6, 10, 1, 3);
    assertArrayEquals(new double[] {6, 10, 4, 1}, Mat4.transform(at, 0.5, 0.5, 1, 1), 1e-5);
    assertArrayEquals(new double[] {2, 4, 1, 1}, Mat4.transform(at, -0.5, -0.5, 0, 1), 1e-5);
  }
}
