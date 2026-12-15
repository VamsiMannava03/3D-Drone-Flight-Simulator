package dronesimulation.model.obstacles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import org.junit.jupiter.api.Test;

class BuildingTest {

  @Test
  void blockStandsOnTheGroundAroundItsCentre() {
    Building b = Building.block("B", 10, 20, 4, 6, 12);
    assertEquals("B", b.name());
    assertEquals(new Vector3D(8, 17, 0), b.min());
    assertEquals(new Vector3D(12, 23, 12), b.max());
    assertEquals(Building.Style.BLOCK, b.style());
    assertEquals(12, b.top());
    assertEquals(0, b.roofHeight());
    assertEquals(12, b.eavesHeight());
  }

  @Test
  void houseHasAPitchedRoof() {
    Building house = Building.house("Elm St 1", 0, 0, 10, 8, 8.5);
    assertEquals(Building.Style.HOUSE, house.style());
    assertEquals(3.2, house.roofHeight(), 1e-9);
    assertEquals(8.5 - 3.2, house.eavesHeight(), 1e-9);
    assertEquals(2, Building.house("Hut", 0, 0, 10, 10, 4).roofHeight(), 1e-9);
  }

  @Test
  void distanceUsesTheWholeBox() {
    Building b = Building.block("B", 0, 0, 2, 2, 10);
    assertEquals(0, b.distanceTo(new Vector3D(0, 0, 5)));
    assertEquals(3, b.distanceTo(new Vector3D(4, 0, 5)), 1e-9);
    assertTrue(b.collidesWith(new Vector3D(0, 0, 10.2), 0.25));
  }

  @Test
  void rejectsBadInput() {
    assertThrows(IllegalArgumentException.class,
        () -> new Building("X", new Vector3D(1, 1, 1), Vector3D.ZERO));
    assertThrows(IllegalArgumentException.class,
        () -> new Building(" ", Vector3D.ZERO, new Vector3D(1, 1, 1)));
    assertThrows(NullPointerException.class,
        () -> new Building("X", Vector3D.ZERO, new Vector3D(1, 1, 1), null));
    assertEquals(Building.Style.BLOCK,
        new Building("Bridge", Vector3D.ZERO, new Vector3D(1, 1, 1)).style());
  }

  @Test
  void buildingsWithTheSameValuesAreEqual() {
    Building a = Building.house("H", 0, 0, 8, 8, 6);
    assertEquals(a, Building.house("H", 0, 0, 8, 8, 6));
    assertEquals(a.hashCode(), Building.house("H", 0, 0, 8, 8, 6).hashCode());
    assertNotEquals(a, Building.block("H", 0, 0, 8, 8, 6));
    assertNotEquals(a, Building.house("G", 0, 0, 8, 8, 6));
    assertNotEquals(a, Building.house("H", 1, 0, 8, 8, 6));
    assertNotEquals(a, "H");
    assertTrue(a.toString().contains("HOUSE"));
  }

  @Test
  public void aHouseRoofIsFourTenthsOfItsShorterSide() {
    // 10 m by 20 m, 30 m tall: 0.4 * 10 = 4 is less than half the height
    Building house = new Building("h1", Vector3D.ZERO, new Vector3D(10, 20, 30),
        Building.Style.HOUSE);
    assertEquals(4, house.roofHeight(), 1e-12);
  }

  @Test
  public void aLowHouseRoofIsHalfItsHeight() {
    // 10 m by 20 m, 6 m tall: half the height (3) is less than 0.4 * 10
    Building house = new Building("h1", Vector3D.ZERO, new Vector3D(10, 20, 6),
        Building.Style.HOUSE);
    assertEquals(3, house.roofHeight(), 1e-12);
  }

  @Test
  public void aHouseRoofUsesTheShorterSideWhenItRunsAlongY() {
    Building house = new Building("h1", Vector3D.ZERO, new Vector3D(20, 10, 30),
        Building.Style.HOUSE);
    assertEquals(4, house.roofHeight(), 1e-12);
  }

  @Test
  public void aLowHouseStandingOnSomethingHasARoofHalfItsOwnHeight() {
    // walls from 2 m to 8 m: half of its own 6 m (3) is less than 0.4 * 10
    Building house = new Building("h1", new Vector3D(0, 0, 2), new Vector3D(10, 20, 8),
        Building.Style.HOUSE);
    assertEquals(3, house.roofHeight(), 1e-12);
  }

  @Test
  void shopIsALowFlatRoofedBuilding() {
    Building shop = Building.shop("Corner Shop", -70, -8, 12, 8, 5);
    assertEquals(Building.Style.SHOP, shop.style());
    assertEquals(new Vector3D(-76, -12, 0), shop.min());
    assertEquals(new Vector3D(-64, -4, 5), shop.max());
    assertEquals(0, shop.roofHeight());
    assertEquals(5, shop.eavesHeight());
  }
}
