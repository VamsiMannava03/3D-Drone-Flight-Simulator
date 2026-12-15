package dronesimulation.view.panel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.physics.Compass;
import dronesimulation.model.physics.ConstantWind;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Tests for {@link WindLabel}. */
public class WindLabelTest {

  @Test
  public void stillAirIsCalm() {
    assertTrue(WindLabel.calm(Vector3D.ZERO));
    assertEquals("Calm", WindLabel.describe(Vector3D.ZERO));
  }

  @Test
  public void airBarelyMovingIsCalmButJustAboveTheLimitIsNot() {
    assertTrue(WindLabel.calm(new Vector3D(0.049, 0, 0)));
    assertFalse(WindLabel.calm(new Vector3D(WindLabel.CALM_SPEED, 0, 0)), "the limit is wind");
    assertFalse(WindLabel.calm(new Vector3D(0.051, 0, 0)));
    assertFalse(WindLabel.calm(new Vector3D(0, 0.051, 0)));
  }

  @Test
  public void onlyTheWindAcrossTheGroundCounts() {
    assertTrue(WindLabel.calm(new Vector3D(0, 0, 3)));
  }

  @Test
  public void airMovingEastIsAWestWind() {
    assertEquals("Wind 5.0 m/s from the west", WindLabel.describe(new Vector3D(5, 0, 0)));
  }

  @Test
  public void theSpeedIsAcrossTheGround() {
    assertEquals("Wind 5.0 m/s from the north-east",
        WindLabel.describe(new Vector3D(-3 * Math.sqrt(0.5) * 5 / 3, -Math.sqrt(0.5) * 5, 9)));
  }

  @ParameterizedTest
  @EnumSource(Compass.class)
  public void everyDirectionIsFoundBack(Compass from) {
    assertEquals(from, WindLabel.from(ConstantWind.from(from, 4).velocity()));
  }

  @Test
  public void aWindBetweenTwoDirectionsGoesToTheNearer() {
    // moving east and a little north: from the west, nearer than from the south-west
    assertEquals(Compass.WEST, WindLabel.from(new Vector3D(5, 1, 0)));
    assertEquals(Compass.SOUTH_WEST, WindLabel.from(new Vector3D(5, 4, 0)));
  }
}
