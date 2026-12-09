package dronesimulation.view.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dronesimulation.model.Vector3D;
import dronesimulation.model.obstacles.BoxObstacle;
import dronesimulation.model.obstacles.Building;
import dronesimulation.model.obstacles.Obstacle;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link Scenery}. */
public class SceneryTest {

  @Test
  public void picksOutTheBuildingsInOrder() {
    Building a = new Building("a", Vector3D.ZERO, new Vector3D(1, 1, 1));
    Building b = new Building("b", new Vector3D(5, 5, 0), new Vector3D(6, 6, 1),
        Building.Style.HOUSE);
    List<Obstacle> obstacles = List.of(a,
        new BoxObstacle("crate", Vector3D.ZERO, new Vector3D(1, 1, 1)), b);
    assertEquals(List.of(a, b), Scenery.buildings(obstacles));
  }
}
