package battlecats;

import battlecode.common.*;
import org.junit.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.*;

import static org.junit.Assert.*;

/** Behavioral scenarios; the controller exposes only the engine's real vision cone. */
public class CollectorTest {
  @Test
  public void normalCargoSurvivesOptionalDiggingWhileEmergencyCargoCanClearItsRoute()
      throws Exception {
    for (int bank : new int[] {1000, 200}) {
      World world = new World(at(16, 5), Direction.EAST);
      world.rawCheese = 20;
      world.globalCheese = bank;
      world.shared[0] = 4;
      world.shared[1] = 5;
      world.shared[2] = 1;
      world.dirtTiles.add(at(15, 5));

      world.takeTurn(new BabyRat(world.id));

      boolean emergency = bank == 200;
      assertEquals(emergency ? 20 - GameConstants.DIG_DIRT_CHEESE_COST : 20,
          world.rawCheese);
      assertEquals(bank, world.globalCheese);
      assertEquals(emergency ? 1 : 0, world.digs.size());
      assertEquals(!emergency, world.dirtTiles.contains(at(15, 5)));
    }
  }

  @Test
  public void workerAcquiresDirtAndPlacesTwoDistinctConstructionKinds() throws Exception {
    World world = new World(at(10, 10), Direction.EAST);
    world.health = 74; // Keep this scenario on construction, below active cat-engagement health.
    world.shared[0] = 2;
    world.shared[1] = 10;
    world.shared[2] = 1;
    world.cheese.put(at(14, 10), 25);
    world.dirtTiles.add(at(11, 10));
    BabyRat worker = new BabyRat(world.id);

    world.takeTurn(worker);

    assertEquals(Arrays.asList(at(11, 10)), world.digs);
    assertEquals(1, world.dirtStock);
    assertFalse(world.dirtTiles.contains(at(11, 10)));
    // Other rats empty the pile; a nearby cat approaches the worker's next position.
    world.cheese.clear();
    world.location = at(10, 10);
    world.direction = Direction.EAST;
    world.robots.add(cat(at(13, 10), Direction.WEST));
    world.shared[2] = world.round / 2 + 1;
    world.takeTurn(worker);

    assertTrue(world.traps.containsValue(TrapType.CAT_TRAP));
    world.robots.clear();
    world.robots.add(cat(at(10, 13), Direction.SOUTH));
    world.location = at(10, 10);
    world.direction = Direction.NORTH;
    world.shared[2] = world.round / 2 + 1;
    world.takeTurn(worker);

    assertEquals(Arrays.asList(at(10, 11)), world.screens);
    assertEquals(0, world.dirtStock);
    assertTrue(world.dirtTiles.contains(at(10, 11)));
  }

  @Test
    public void bitesAndEscapesThenResumesItsCollectionTrip() throws Exception {
        World world = collectorWorld();
        world.globalCheese = 0;
        world.cheese.put(at(9, 4), 35);
        world.robots.add(cat(at(6, 5), Direction.WEST));
        BabyRat baby = new BabyRat(world.id);

        world.takeTurn(baby);

        assertEquals(Arrays.asList(at(6, 5)), world.attacks);
        assertTrue(world.location.distanceSquaredTo(at(6, 5)) > 1);
        world.robots.removeIf(robot -> robot.getType() == UnitType.CAT);
        runUntilDelivered(baby, world, 35, 40);
    }

  @Test
    public void remembersCatSeenBeforeTurningTowardDelivery() throws Exception {
        World world = collectorWorld();
        BabyRat baby = new BabyRat(world.id);
        world.takeTurn(baby); // Learn the king while facing it.
        world.location = at(5, 5);
        world.direction = Direction.WEST;
        world.rawCheese = 40;
        world.robots.add(cat(at(3, 5), Direction.EAST));
        assertTrue(world.visible(at(4, 5)));

        world.takeTurn(baby);

        assertEquals("Immediate banking has priority over a bite", 40, world.delivered);
        assertTrue(world.attacks.isEmpty());
        assertNotEquals("Turning toward home must not erase the cat threat", at(5, 5), world.location);
        assertTrue(world.location.distanceSquaredTo(at(4, 5)) > 1);
    }

  @Test
    public void buildsOneCatTrapAndStillEscapesInTheSameTurn() throws Exception {
        World world = collectorWorld();
        world.globalCheese = 500;
        // A wounded worker keeps the existing construction/escape path, without active engagement.
        world.health = 74;
        world.robots.add(cat(at(6, 5), Direction.WEST));

        world.takeTurn(new BabyRat(world.id));

        assertEquals(1, world.traps.size());
        assertEquals(TrapType.CAT_TRAP, world.traps.get(at(6, 4)));
        assertEquals(490, world.globalCheese);
        assertTrue("Trap and bite share the action cooldown", world.attacks.isEmpty());
        assertTrue("Construction must not prevent escape movement",
                world.location.distanceSquaredTo(at(6, 5)) > 1);
    }

  @Test
  public void emergencyDepositStillUsesAvailableMovementToEscapeCat() throws Exception {
    World world = collectorWorld();
    world.globalCheese = 0;
    world.rawCheese = 20;
    world.robots.add(cat(at(6, 5), Direction.WEST));

    world.takeTurn(new BabyRat(world.id));

    assertEquals(20, world.delivered);
    assertTrue(world.location.distanceSquaredTo(at(6, 5)) > 1);
  }

  @Test
  public void emergencyCarrierStillEscapesAVisibleCat() throws Exception {
    World world = new World(at(5, 5), Direction.EAST);
    world.globalCheese = 0;
    world.rawCheese = 10;
    world.shared[0] = 15;
    world.shared[1] = 5;
    world.shared[2] = 1;
    world.robots.add(cat(at(6, 5), Direction.WEST));

    world.takeTurn(new BabyRat(world.id));

    assertTrue(world.location.distanceSquaredTo(at(6, 5)) > 1);
    assertEquals(10, world.rawCheese);
    assertTrue(world.traps.isEmpty());
  }

  @Test
  public void pickupForHungryKingImmediatelyStartsDelivery() throws Exception {
    World world = collectorWorld();
    world.globalCheese = 0;
    world.cheese.put(at(6, 6), 10);

    world.takeTurn(new BabyRat(world.id));

    assertEquals(Arrays.asList(at(6, 6)), world.pickups);
    assertEquals(10, world.delivered);
    assertEquals(0, world.rawCheese);
  }

  @Test
  public void hungryCarrierWithoutSignalLooksBehindForHome() throws Exception {
    World world = new World(at(7, 5), Direction.EAST);
    world.robots.add(king(101, Team.A, at(4, 5)));
    world.globalCheese = 0;
    world.rawCheese = 10;
    BabyRat baby = new BabyRat(world.id);

    world.takeTurn(baby);
    assertEquals(at(7, 5), world.location);
    runUntilDelivered(baby, world, 10, 8);

    assertEquals(10, world.globalCheese);
  }

  @Test
  public void carrierFollowsFreshHomeBroadcastWhenKingMovesOutsideVision() throws Exception {
    World world = new World(at(5, 5), Direction.EAST);
    world.globalCheese = 100;
    world.rawCheese = 10;
    world.shared[0] = 15;
    world.shared[1] = 5;
    world.shared[2] = 1;
    BabyRat baby = new BabyRat(world.id);
    world.takeTurn(baby);
    assertEquals(at(6, 5), world.location);

    world.shared[0] = 6;
    world.shared[1] = 15;
    world.shared[2] = world.round / 2 + 1;
    world.robots.add(king(101, Team.A, at(6, 15)));
    world.takeTurn(baby);

    assertEquals("The current king signal replaces the distant cached destination",
        at(6, 6), world.location);
  }

  @Test
  public void emergencyTripContinuesWhenAnotherCarrierRefillsTheBank() throws Exception {
    World world = new World(at(5, 5), Direction.EAST);
    world.robots.add(king(101, Team.A, at(15, 5)));
    world.globalCheese = 100;
    world.rawCheese = 10;
    world.shared[0] = 15;
    world.shared[1] = 5;
    world.shared[2] = 1;
    BabyRat baby = new BabyRat(world.id);

    world.takeTurn(baby);
    assertEquals(at(6, 5), world.location);
    world.globalCheese = 1000;
    world.cheese.put(at(7, 5), 30);
    runUntilDelivered(baby, world, 10, 15);

    assertEquals("An already committed carrier must finish its food trip", 10, world.delivered);
    assertTrue("A delivery trip does not detour to collect more", world.pickups.isEmpty());
  }

  @Test
  public void hungryKingGetsSmallCargoBeforeOptionalActions() throws Exception {
    for (int cargo : new int[] {1, 20}) {
      World world = collectorWorld();
      world.globalCheese = 200;
      world.rawCheese = cargo;
      world.cooperation = false;
      world.robots.add(baby(201, Team.B, at(6, 5)));
      world.robots.add(baby(202, Team.B, at(6, 4)));

      world.takeTurn(new BabyRat(world.id));

      assertEquals(cargo, world.delivered);
      assertEquals(200 + cargo, world.globalCheese);
      assertTrue(world.attacks.isEmpty());
    }
  }

  @Test
  public void protectedWorkerKeepsItsBitingPositionBeforeOptionalConstruction() throws Exception {
    World world = new World(at(0, 0), Direction.EAST);
    world.walls.add(at(1, 0));
    world.robots.add(king(101, Team.A, at(4, 2)));
    world.robots.add(cat(at(1, 1), Direction.SOUTH));

    world.takeTurn(new BabyRat(world.id));

    assertEquals(Arrays.asList(at(1, 1)), world.attacks);
    assertEquals(at(0, 0), world.location);
    assertTrue(world.traps.isEmpty());
    assertEquals("Only free bites are used", 1000, world.globalCheese);
  }

  @Test
  public void emptyWorkerBitesBeforeEconomicFacingCanHideTheCat() throws Exception {
    World world = collectorWorld();
    world.cheese.put(at(9, 4), 35);
    BabyRat baby = new BabyRat(world.id);
    world.takeTurn(baby);
    world.location = at(5, 5);
    world.direction = Direction.WEST;
    world.robots.add(cat(at(3, 5), Direction.EAST));

    world.takeTurn(baby);

    assertEquals(Arrays.asList(at(4, 5)), world.attacks);
    assertTrue("The bite does not replace escape on an exposed tile",
        world.location.distanceSquaredTo(at(4, 5)) > 1);
    assertTrue(world.traps.isEmpty());
  }

  @Test
  public void stalePublicationRetainsAPreviouslyKnownRemoteHome() throws Exception {
    World world = new World(at(16, 5), Direction.EAST);
    world.shared[0] = 4;
    world.shared[1] = 5;
    world.shared[2] = 1;
    world.rawCheese = 20;
    BabyRat baby = new BabyRat(world.id);
    world.takeTurn(baby);
    world.round = 10;
    world.shared[1] = 12;

    world.takeTurn(baby);

    assertEquals("A stale message must not replace the remembered delivery destination", at(14, 5),
        world.location);
    assertEquals(20, world.rawCheese);
  }

  @Test
  public void visibleKingTakesPriorityOverARemotePublication() throws Exception {
    World world = new World(at(16, 5), Direction.EAST);
    world.robots.add(king(101, Team.A, at(19, 5)));
    world.shared[0] = 4;
    world.shared[1] = 5;
    world.shared[2] = 1;
    world.rawCheese = 20;

    world.takeTurn(new BabyRat(world.id));

    assertEquals(20, world.delivered);
    assertEquals(Arrays.asList(101), world.recipientIds);
  }

  @Test
  public void stalePublicationLeavesTheExistingHomeScanInControl() throws Exception {
    World world = new World(at(16, 5), Direction.EAST);
    world.shared[0] = 4;
    world.shared[1] = 5;
    world.shared[2] = 1;
    world.round = 10;
    world.rawCheese = 20;

    world.takeTurn(new BabyRat(world.id));

    assertEquals(at(16, 5), world.location);
    assertEquals(1, world.turns);
    assertEquals(20, world.rawCheese);
  }

  @Test
  public void freshRemoteHomeStartsDeliveryWithoutScanningForTheKing() throws Exception {
    World world = new World(at(16, 5), Direction.EAST);
    world.robots.add(king(101, Team.A, at(4, 5)));
    world.shared[0] = 4;
    world.shared[1] = 5;
    world.shared[2] = 1;
    world.rawCheese = 20;

    world.takeTurn(new BabyRat(world.id));

    assertEquals("A full carrier should travel toward the remote home immediately", at(15, 5),
        world.location);
    assertEquals(20, world.rawCheese);
  }

  @Test
  public void freshPublicationUpdatesARememberedKingOutsideVision() throws Exception {
    World world = new World(at(16, 5), Direction.EAST);
    world.shared[0] = 4;
    world.shared[1] = 5;
    world.shared[2] = 1;
    world.rawCheese = 20;
    BabyRat baby = new BabyRat(world.id);
    world.takeTurn(baby);
    world.shared[1] = 12;
    world.shared[2] = world.round / 2 + 1;

    world.takeTurn(baby);

    assertEquals("The next delivery step must use the king's updated location", at(14, 6),
        world.location);
    assertEquals(20, world.rawCheese);
  }

  @Test
  public void aLoadedWorkerTakesOneCloseSafePileBeforeGoingHome() throws Exception {
    // SPEC: With 20-39 cheese, a worker away from the king may take one close pile.
    // VALUE: It tops up only when that cannot delay needed food or walk into visible danger.
    Object[][] cases = {
      {"close safe pile", 20, 1000, null, true},
      {"just below the load limit", 39, 1000, null, true},
      {"at the load limit", 40, 1000, null, false},
      {"food is low", 20, 200, null, false},
      {"enemy in view", 20, 1000, baby(202, Team.B, at(7, 6)), false},
      {"cat in view", 20, 1000, cat(at(8, 6), Direction.WEST), false},
    };
    for (Object[] c : cases) {
      World world = new World(at(5, 5), Direction.EAST);
      world.robots.add(king(101, Team.A, at(10, 5)));
      world.rawCheese = (int) c[1];
      world.globalCheese = (int) c[2];
      if (c[3] != null) {
        world.robots.add((RobotInfo) c[3]);
      }
      MapLocation pile = at(6, 5);
      world.cheese.put(pile, 5);

      world.takeTurn(new BabyRat(world.id));

      assertEquals((String) c[0], (boolean) c[4] ? Arrays.asList(pile) : Collections.emptyList(),
          world.pickups);
    }
  }

  @Test
  public void aFighterHoldsTheFrontOnceCooperationEnds() throws Exception {
    // SPEC: After cooperation, an empty fighter heads for the front instead of visible cheese.
    // VALUE: Collectors and cooperation-time fighters keep collecting.
    // The 24x24 test map centers on (12, 12), so the front for a king at (2, 2) is (9, 9).
    assertEquals(at(9, 9), BabyRat.frontLocation(at(2, 2), 24, 24));
    Object[][] cases = {
      {"fighter after cooperation", true, false, at(4, 4)},
      {"fighter during cooperation", true, true, at(3, 4)},
      {"collector after cooperation", false, false, at(3, 4)},
    };
    for (Object[] c : cases) {
      World world = new World(at(3, 3), Direction.NORTH);
      world.robots.add(king(101, Team.A, at(2, 2)));
      world.shared[0] = 2;
      world.shared[1] = 2;
      world.shared[2] = 1;
      world.cooperation = (boolean) c[2];
      world.cheese.put(at(3, 6), 5);

      world.takeTurn(new BabyRat(world.id, (boolean) c[1]));

      assertEquals((String) c[0], c[3], world.location);
    }
  }

  @Test
  public void aFighterEvadesACatItWillNotEngage() throws Exception {
    // SPEC: A fighter walking to the front evades a visible cat like a collector would.
    // VALUE: It does not step toward the cat on its way to the front at (9, 9).
    World world = new World(at(3, 3), Direction.NORTH);
    world.robots.add(king(101, Team.A, at(2, 2)));
    world.shared[0] = 2;
    world.shared[1] = 2;
    world.shared[2] = 1;
    world.cooperation = false;
    world.health = 74; // Below active cat-engagement health, so only evasion applies.
    // Close enough and facing the fighter, so CatTactics rates the current tile as risky.
    MapLocation cat = at(4, 5);
    world.robots.add(cat(cat, Direction.SOUTH));
    assertTrue(world.visible(cat));
    int before = world.location.distanceSquaredTo(cat);

    world.takeTurn(new BabyRat(world.id, true));

    assertNotEquals(at(4, 4), world.location);
    assertTrue("moved away from the cat", world.location.distanceSquaredTo(cat) > before);
  }

  @Test
  public void depositsTwentyWithoutWaitingForAnotherPile() throws Exception {
    int[] startingLoads = {0, 19, 20, 21};
    for (int cargo : startingLoads) {
      World world = collectorWorld();
      world.rawCheese = cargo;
      MapLocation anotherPile = at(6, 5);
      world.cheese.put(anotherPile, 5);

      world.takeTurn(new BabyRat(world.id));

      boolean shouldReturn = cargo >= 20;
      boolean crossesThresholdAfterPickup = !shouldReturn && cargo + 5 >= 20;
      int expectedDelivered = shouldReturn ? cargo : (crossesThresholdAfterPickup ? cargo + 5 : 0);
      int expectedRemaining = shouldReturn || crossesThresholdAfterPickup ? 0 : cargo + 5;
      assertEquals("Delivered from starting load " + cargo,
          expectedDelivered, world.delivered);
      assertEquals("Cargo remaining from starting load " + cargo,
          expectedRemaining, world.rawCheese);
      assertEquals("A returning worker leaves the other pile alone",
          shouldReturn ? Collections.emptyList() : Arrays.asList(anotherPile), world.pickups);
    }
  }

    @Test
    public void collectsDeliversAndStartsAnotherTrip() throws Exception {
        World world = collectorWorld();
        world.cheese.put(at(9, 4), 35);
        BabyRat baby = new BabyRat(world.id);

        runUntilDelivered(baby, world, 35, 35);
        assertEquals(0, world.rawCheese);
        assertEquals(Arrays.asList(at(9, 4)), world.pickups);

        // New cheese appears in the collector's view after its first delivery.
        world.cheese.put(at(10, 6), 25);
        assertTrue(world.visible(at(10, 6)));
        runUntilDelivered(baby, world, 60, 35);

        assertEquals(0, world.rawCheese);
        assertEquals(Arrays.asList(at(9, 4), at(10, 6)), world.pickups);
        assertEquals(2, world.transfers.size());
    }

    @Test
    public void newbornLooksBehindItForItsKingBeforeLeaving() throws Exception {
        World world = new World(at(7, 5), Direction.EAST);
        world.robots.add(king(101, Team.A, at(4, 5)));
        world.cheese.put(at(10, 5), 30);
        BabyRat baby = new BabyRat(world.id);
        assertFalse(world.visible(at(4, 5)));

        world.takeTurn(baby);
        assertEquals(at(7, 5), world.location);
        assertEquals(0, world.rawCheese);
        assertEquals(1, world.turns);

        for (int i = 0; i < 4 && world.kingSightings == 0; i++) {
            world.takeTurn(baby);
        }
        assertTrue("The newborn must discover its king outside its initial FOV", world.kingSightings > 0);
    }

    @Test
    public void replacesCheeseTargetWhenAnotherRatHasEmptiedIt() throws Exception {
        World world = collectorWorld();
        MapLocation depleted = at(9, 4);
        MapLocation replacement = at(7, 4);
        world.cheese.put(depleted, 20);
        BabyRat baby = new BabyRat(world.id);
        world.takeTurn(baby);
        assertEquals(0, world.rawCheese);

        world.cheese.remove(depleted);
        world.cheese.put(replacement, 15);
        assertTrue(world.visible(depleted));
        assertTrue(world.visible(replacement));
        world.takeTurn(baby);

        assertEquals(15, world.rawCheese);
        assertEquals(Arrays.asList(replacement), world.pickups);
    }

    @Test
    public void deliversAtReachableKingEdgeWithoutReachingItsCenter() throws Exception {
        World world = new World(at(5, 5), Direction.EAST);
        MapLocation center = at(9, 5);
        world.robots.add(king(101, Team.A, center));
        world.rawCheese = 40;
        BabyRat baby = new BabyRat(world.id);
        assertTrue(world.location.distanceSquaredTo(center) > GameConstants.CHEESE_TRANSFER_RADIUS_SQUARED);

        world.takeTurn(baby);

        assertEquals(40, world.delivered);
        assertEquals(at(5, 5), world.location);
        assertNotEquals(center, world.transfers.get(0));
    }

    @Test
    public void retainsCargoAndFindsAnotherFriendlyKingWhenHomeIsLost() throws Exception {
        World world = collectorWorld();
        world.cheese.put(at(9, 4), 30);
        BabyRat baby = new BabyRat(world.id);
        for (int i = 0; i < 15 && world.rawCheese == 0; i++) {
            world.takeTurn(baby);
        }
        assertEquals(30, world.rawCheese);

        world.robots.clear();
        world.robots.add(king(201, Team.B, at(8, 7)));
        RobotInfo replacement = king(102, Team.A, at(12, 5));
        world.robots.add(replacement);
        world.takeTurn(baby);
        assertEquals("Cargo must survive discovery that the old king is gone", 30, world.rawCheese);
        runUntilDelivered(baby, world, 30, 35);

        assertEquals(0, world.rawCheese);
        assertEquals(Arrays.asList(replacement.getID()), world.recipientIds);
    }

    @Test
    public void navigationDetoursAroundWall() throws Exception {
        World world = new World(at(4, 4), Direction.EAST);
        world.walls.addAll(Arrays.asList(at(5, 3), at(5, 4), at(5, 5)));
        Navigation navigation = new Navigation(world.id);
        MapLocation destination = at(8, 4);

        for (int i = 0; i < 20 && !world.location.equals(destination); i++) {
            navigation.moveToward(world.rc, destination);
            world.nextRound();
        }
        assertEquals(destination, world.location);
        assertTrue("The route must include a detour", world.moves > 4);
    }

    @Test
    public void triesDifferentCheeseAfterAnUnreachableTarget() throws Exception {
        World world = collectorWorld();
        MapLocation inaccessible = at(8, 4);
        MapLocation alternative = at(9, 5);
        world.cheese.put(inaccessible, 20);
        world.cheese.put(alternative, 25);
        for (Direction direction : Direction.values()) {
            if (direction != Direction.CENTER) world.walls.add(world.location.add(direction));
        }
        BabyRat baby = new BabyRat(world.id);

        for (int i = 0; i < 82; i++) world.takeTurn(baby);
        assertEquals(0, world.rawCheese);
        world.walls.clear();
        for (int i = 0; i < 8 && world.rawCheese == 0; i++) world.takeTurn(baby);

        assertEquals("An unreachable pile should not prevent trying another observed pile", 25, world.rawCheese);
        assertEquals(Arrays.asList(alternative), world.pickups);
        assertEquals(Integer.valueOf(20), world.cheese.get(inaccessible));
    }

    @Test
    public void navigationRecoversAfterTemporaryTrafficClears() throws Exception {
        World world = new World(at(5, 5), Direction.EAST);
        world.walls.addAll(Arrays.asList(at(6, 5), at(6, 4), at(5, 4), at(4, 4)));
        Navigation navigation = new Navigation(world.id);
        MapLocation destination = at(15, 5);
        navigation.moveToward(world.rc, destination);
        world.nextRound();
        world.walls.clear();

        for (int i = 0; i < 24 && !world.location.equals(destination); i++) {
            navigation.moveToward(world.rc, destination);
            world.nextRound();
        }
        assertEquals("Cleared traffic must not leave the rat walking in a cycle", destination, world.location);
    }

    @Test
    public void navigationClearsWallLongerThanEightSteps() throws Exception {
        World world = new World(at(6, 10), Direction.EAST);
        for (int y = 4; y <= 16; y++) {
            world.walls.add(at(7, y));
        }
        Navigation navigation = new Navigation(world.id);
        MapLocation destination = at(10, 10);

        for (int i = 0; i < 45 && !world.location.equals(destination); i++) {
            navigation.moveToward(world.rc, destination);
            world.nextRound();
        }
        assertEquals("BugNav must clear walls wider than the old 8-step reset",
                destination, world.location);
    }

    @Test
    public void navigationEscapesLShapedInteriorCornerWithoutLooping() throws Exception {
        // Reviewer regression test: walls at (7,7..11) and (4..6,7), start (6,9), target (9,12).
        World world = new World(at(6, 9), Direction.NORTHEAST);
        for (int y = 7; y <= 11; y++) {
            world.walls.add(at(7, y));
        }
        for (int x = 4; x <= 6; x++) {
            world.walls.add(at(x, 7));
        }
        Navigation navigation = new Navigation(world.id); // id=2 -> clockwise=true
        MapLocation destination = at(9, 12);

        for (int i = 0; i < 40 && !world.location.equals(destination); i++) {
            navigation.moveToward(world.rc, destination);
            world.nextRound();
        }
        assertEquals("BugNav must escape an L-shaped interior corner", destination, world.location);
    }

    @Test
    public void navigationFlipsDirectionAfterHittingMapEdge() throws Exception {
        // Wall blocks east from (2, 1) down to y=0 (map edge) and up to y=3; target at (5, 1).
        World world = new World(at(2, 1), Direction.EAST);
        for (int y = 0; y <= 3; y++) {
            world.walls.add(at(3, y));
        }
        Navigation navigation = new Navigation(world.id); // clockwise=true heads south into y=0 edge
        MapLocation destination = at(5, 1);

        for (int i = 0; i < 30 && !world.location.equals(destination); i++) {
            navigation.moveToward(world.rc, destination);
            world.nextRound();
        }
        assertEquals("BugNav must flip hug direction when hitting map boundary",
                destination, world.location);
    }

    @Test
    public void workerSweepsAdjacentPilesAndMovesInSameTurn() throws Exception {
        World world = new World(at(5, 5), Direction.EAST);
        world.robots.add(king(101, Team.A, at(15, 5)));
        world.shared[0] = 15;
        world.shared[1] = 5;
        world.shared[2] = 1;
        MapLocation pile1 = at(6, 5);
        MapLocation pile2 = at(6, 6);
        world.cheese.put(pile1, 15);
        world.cheese.put(pile2, 10);

        world.takeTurn(new BabyRat(world.id));

        assertEquals(25, world.rawCheese);
        assertEquals(2, world.pickups.size());
        assertEquals("Worker must step toward the king in the same turn after crossing 20",
                at(6, 5), world.location);
    }

    @Test
    public void postTurnPickupCrossingThresholdReturnsInsteadOfExploring() throws Exception {
        // Worker remembers a pile at (6, 5), is turned away (WEST) on turn 2, turns back via face,
        // picks up 20 cheese after facing, and must move toward the king at (15, 5) on that turn.
        World world = new World(at(5, 5), Direction.EAST);
        world.robots.add(king(101, Team.A, at(15, 5)));
        world.shared[0] = 15;
        world.shared[1] = 5;
        world.shared[2] = 1;
        MapLocation pile = at(6, 5);
        world.cheese.put(pile, 20);
        // Put pile at (7, 5) on turn 1 so worker remembers it, then move pile next to rat facing WEST.
        world.cheese.clear();
        world.cheese.put(at(8, 5), 20);
        BabyRat baby = new BabyRat(world.id);
        world.takeTurn(baby); // remembers (8, 5) and moves to (6, 5)
        world.location = at(7, 5);
        world.direction = Direction.WEST; // facing away from remembered (8, 5)
        world.shared[2] = world.round / 2 + 1;

        world.takeTurn(baby);

        assertEquals(Arrays.asList(at(8, 5)), world.pickups);
        assertEquals(20, world.rawCheese);
        assertEquals("Post-turn pickup crossing 20 must step toward king at (15, 5)",
                at(8, 5), world.location);
    }

    @Test
    public void distanceScaledTopUpBoundariesAndHurtReturn() throws Exception {
        Object[][] cases = {
            {"close (distSq=100) caps at 40", at(10, 2), 40, 100, false},
            {"mid (distSq=101) tops up at 59", at(10, 3), 59, 100, true},
            {"mid (distSq=101) caps at 60", at(10, 3), 60, 100, false},
            {"far (distSq=226) tops up at 79", at(5, 3), 79, 100, true},
            {"far (distSq=226) caps at 80", at(5, 3), 80, 100, false},
            {"hurt boundary (hp=40) returns at 45", at(5, 3), 45, 40, false},
            {"above hurt boundary (hp=41) tops up at 45", at(5, 3), 45, 41, true},
        };
        for (Object[] c : cases) {
            MapLocation start = (MapLocation) c[1];
            World world = new World(start, Direction.EAST);
            world.robots.add(king(101, Team.A, at(20, 2)));
            world.shared[0] = 20;
            world.shared[1] = 2;
            world.shared[2] = 1;
            world.rawCheese = (int) c[2];
            world.health = (int) c[3];
            MapLocation pile = start.add(Direction.EAST);
            world.cheese.put(pile, 5);

            world.takeTurn(new BabyRat(world.id));

            assertEquals((String) c[0],
                    (boolean) c[4] ? Arrays.asList(pile) : Collections.emptyList(),
                    world.pickups);
        }
    }

    private static World collectorWorld() {
        World world = new World(at(5, 5), Direction.EAST);
        world.robots.add(king(101, Team.A, at(8, 7)));
        return world;
    }

    private static void runUntilDelivered(BabyRat baby, World world, int total, int maxTurns) throws Exception {
        for (int i = 0; i < maxTurns && world.delivered < total; i++) {
            world.takeTurn(baby);
        }
        assertEquals("The collector must complete its cheese round trip", total, world.delivered);
    }

    private static MapLocation at(int x, int y) {
        return new MapLocation(x, y);
    }

    private static RobotInfo king(int id, Team team, MapLocation center) {
        return new RobotInfo(id, team, UnitType.RAT_KING, 600, center, Direction.EAST, 0, 0, null);
    }

    private static RobotInfo cat(MapLocation anchor, Direction direction) {
        return new RobotInfo(301, Team.NEUTRAL, UnitType.CAT, 4000, anchor, direction, 0, 0, null);
    }

    private static RobotInfo baby(int id, Team team, MapLocation location) {
        return new RobotInfo(id, team, UnitType.BABY_RAT, 100, location, Direction.EAST, 0, 0, null);
    }

    /** Minimal scenario world, not a second strategy implementation or an engine substitute. */
    private static final class World implements InvocationHandler {
        final int id = 2;
        final int size = 24;
        final Map<MapLocation, Integer> cheese = new LinkedHashMap<>();
        final Map<MapLocation, TrapType> traps = new HashMap<>();
        final Set<MapLocation> walls = new HashSet<>();
        final Set<MapLocation> dirtTiles = new HashSet<>();
        final List<MapLocation> digs = new ArrayList<>();
        final List<MapLocation> screens = new ArrayList<>();
        final List<RobotInfo> robots = new ArrayList<>();
        final List<MapLocation> pickups = new ArrayList<>();
        final List<MapLocation> attacks = new ArrayList<>();
        final List<MapLocation> transfers = new ArrayList<>();
        final List<Integer> recipientIds = new ArrayList<>();
        final RobotController rc;
        MapLocation location;
        Direction direction;
        int round = 1;
        int rawCheese;
        int globalCheese = 1000;
        int health = 100;
        int dirtStock;
        final int[] shared = new int[GameConstants.SHARED_ARRAY_SIZE];
        int delivered;
        int turns;
        int moves;
        int kingSightings;
        int robotScans;
        boolean movementReady = true;
        boolean turningReady = true;
        boolean actionReady = true;
        boolean cooperation = true;

        World(MapLocation location, Direction direction) {
            this.location = location;
            this.direction = direction;
            rc = (RobotController) Proxy.newProxyInstance(RobotController.class.getClassLoader(),
                    new Class<?>[] {RobotController.class}, this);
        }

        void takeTurn(BabyRat baby) throws Exception {
            baby.takeTurn(rc);
            nextRound();
        }

        void nextRound() {
            round++;
            movementReady = turningReady = actionReady = true;
        }

        boolean onMap(MapLocation target) {
            return target.x >= 0 && target.y >= 0 && target.x < size && target.y < size;
        }

        boolean visible(MapLocation target) {
            return onMap(target) && location.isWithinDistanceSquared(target,
                    UnitType.BABY_RAT.visionConeRadiusSquared, direction, UnitType.BABY_RAT.visionConeAngle, false);
        }

        RobotInfo robotAt(MapLocation target) {
            for (RobotInfo robot : robots) {
                for (MapLocation part : robot.getType().getAllTypeLocations(robot.getLocation())) {
                    if (part.equals(target)) return robot;
                }
            }
            return null;
        }

        MapInfo info(MapLocation target) {
            boolean wall = walls.contains(target);
            return new MapInfo(target, !wall && !dirtTiles.contains(target), null, wall,
                    dirtTiles.contains(target),
                    cheese.getOrDefault(target, 0), traps.getOrDefault(target, TrapType.NONE), false);
        }

        boolean canMove(Direction step) {
            MapLocation target = location.add(step);
            return movementReady && step != Direction.CENTER && onMap(target)
                    && !walls.contains(target) && !dirtTiles.contains(target)
                    && robotAt(target) == null;
        }

        boolean canPickUp(MapLocation target) {
            return visible(target) && location.distanceSquaredTo(target) <= GameConstants.CHEESE_PICK_UP_RADIUS_SQUARED
                    && cheese.getOrDefault(target, 0) > 0;
        }

        boolean canTransfer(MapLocation target, int amount) {
            RobotInfo recipient = robotAt(target);
            return actionReady && visible(target) && amount > 0 && rawCheese >= amount
                    && location.distanceSquaredTo(target) <= GameConstants.CHEESE_TRANSFER_RADIUS_SQUARED
                    && recipient != null && recipient.getTeam() == Team.A;
        }

        boolean canTrap(MapLocation target) {
            return actionReady && visible(target) && globalCheese + rawCheese >= 10
                    && location.distanceSquaredTo(target) <= GameConstants.BUILD_DISTANCE_SQUARED
                    && !walls.contains(target) && robotAt(target) == null && !traps.containsKey(target);
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case "getID": return id;
                case "getRoundNum": return round;
                case "getMapWidth": case "getMapHeight": return size;
                case "getTeam": return Team.A;
                case "getType": return UnitType.BABY_RAT;
                case "getHealth": return health;
                case "isCooperation": return cooperation;
                case "getLocation": return location;
                case "getDirection": return direction;
                case "getRawCheese": return rawCheese;
                case "getGlobalCheese": return globalCheese;
                case "readSharedArray": return shared[(Integer) args[0]];
                case "isBeingCarried": case "isBeingThrown": return false;
                // No scenario here has seven allied Baby Rats in one 3x3, so the engine refuses.
                case "canBecomeRatKing": return false;
                case "isMovementReady": return movementReady;
                case "isActionReady": return actionReady;
                case "getActionCooldownTurns": return actionReady ? 0 : 10;
                case "getAllCheese": return rawCheese + globalCheese;
                case "getDirt": return dirtStock;
                case "canPlaceDirt": {
                    MapLocation target = (MapLocation) args[0];
                    return actionReady && dirtStock > 0 && visible(target)
                            && location.distanceSquaredTo(target) <= GameConstants.BUILD_DISTANCE_SQUARED
                            && info(target).isPassable() && robotAt(target) == null;
                }
                case "placeDirt": {
                    MapLocation target = (MapLocation) args[0];
                    assertTrue(actionReady && dirtStock > 0 && info(target).isPassable());
                    dirtTiles.add(target);
                    screens.add(target);
                    dirtStock--;
                    actionReady = false;
                    return null;
                }
                case "canRemoveDirt": {
                    MapLocation target = (MapLocation) args[0];
                    return actionReady && visible(target) && dirtTiles.contains(target)
                            && location.distanceSquaredTo(target) <= GameConstants.BUILD_DISTANCE_SQUARED
                            && rawCheese + globalCheese >= GameConstants.DIG_DIRT_CHEESE_COST;
                }
                case "removeDirt": {
                    MapLocation target = (MapLocation) args[0];
                    assertTrue(actionReady && visible(target) && dirtTiles.remove(target));
                    int cargoCost = Math.min(rawCheese, GameConstants.DIG_DIRT_CHEESE_COST);
                    rawCheese -= cargoCost;
                    globalCheese -= GameConstants.DIG_DIRT_CHEESE_COST - cargoCost;
                    dirtStock++;
                    digs.add(target);
                    actionReady = false;
                    return null;
                }
                case "onTheMap": return onMap((MapLocation) args[0]);
                case "canSenseLocation": return visible((MapLocation) args[0]);
                case "senseRobotAtLocation": {
                    MapLocation target = (MapLocation) args[0];
                    assertTrue("Code attempted to sense outside its FOV", visible(target));
                    return robotAt(target);
                }
                case "senseNearbyRobots": {
                    robotScans++;
                    List<RobotInfo> visibleRobots = new ArrayList<>();
                    Team team = args == null || args.length < 2 ? null : (Team) args[1];
                    for (RobotInfo robot : robots) {
                        if (team != null && robot.getTeam() != team) continue;
                        for (MapLocation part : robot.getType().getAllTypeLocations(robot.getLocation())) {
                            if (visible(part)) {
                                visibleRobots.add(robot);
                                if (robot.getType() == UnitType.RAT_KING && robot.getTeam() == Team.A) kingSightings++;
                                break;
                            }
                        }
                    }
                    return visibleRobots.toArray(new RobotInfo[0]);
                }
                case "senseMapInfo": {
                    MapLocation target = (MapLocation) args[0];
                    assertTrue("Code attempted to sense outside its FOV", visible(target));
                    return info(target);
                }
                case "senseNearbyMapInfos": {
                    List<MapInfo> sensed = new ArrayList<>();
                    for (int x = 0; x < size; x++) {
                        for (int y = 0; y < size; y++) {
                            MapLocation target = at(x, y);
                            if (visible(target)) sensed.add(info(target));
                        }
                    }
                    return sensed.toArray(new MapInfo[0]);
                }
                case "canTurn": return turningReady && (args == null || args.length == 0 || args[0] != direction);
                case "turn":
                    assertTrue("Turn attempted during cooldown", turningReady);
                    assertNotEquals(direction, args[0]);
                    direction = (Direction) args[0];
                    turningReady = false;
                    turns++;
                    return null;
                case "canMove": return canMove((Direction) args[0]);
                case "canPlaceCatTrap": return canTrap((MapLocation) args[0]);
                case "placeCatTrap": {
                    MapLocation target = (MapLocation) args[0];
                    assertTrue("Illegal Cat Trap placement", canTrap(target));
                    traps.put(target, TrapType.CAT_TRAP);
                    int localCost = Math.min(rawCheese, TrapType.CAT_TRAP.buildCost);
                    rawCheese -= localCost;
                    globalCheese -= TrapType.CAT_TRAP.buildCost - localCost;
                    actionReady = false;
                    return null;
                }
                case "canAttack": {
                    MapLocation target = (MapLocation) args[0];
                    RobotInfo robot = robotAt(target);
                    return actionReady && visible(target)
                            && location.distanceSquaredTo(target) <= GameConstants.ATTACK_DISTANCE_SQUARED
                            && robot != null && robot.getTeam() != Team.A;
                }
                case "attack":
                    assertEquals("Only zero-cheese bites are part of this draft", 1, args.length);
                    assertTrue(actionReady && visible((MapLocation) args[0]));
                    attacks.add((MapLocation) args[0]);
                    RobotInfo victim = robotAt((MapLocation) args[0]);
                    if (victim.getType() != UnitType.CAT) cooperation = false;
                    actionReady = false;
                    return null;
                case "move":
                    assertTrue("Move attempted into an occupied/walled tile or during cooldown", canMove((Direction) args[0]));
                    location = location.add((Direction) args[0]);
                    movementReady = false;
                    moves++;
                    return null;
                case "canPickUpCheese": return canPickUp((MapLocation) args[0]);
                case "pickUpCheese": {
                    MapLocation target = (MapLocation) args[0];
                    assertTrue("Illegal cheese pickup", canPickUp(target));
                    rawCheese += cheese.remove(target);
                    pickups.add(target);
                    return null;
                }
                case "canTransferCheese": return canTransfer((MapLocation) args[0], (Integer) args[1]);
                case "transferCheese": {
                    MapLocation target = (MapLocation) args[0];
                    int amount = (Integer) args[1];
                    assertTrue("Illegal cheese transfer", canTransfer(target, amount));
                    assertEquals("Collectors must deliver to kings", UnitType.RAT_KING, robotAt(target).getType());
                    rawCheese -= amount;
                    delivered += amount;
                    globalCheese += amount;
                    actionReady = false;
                    transfers.add(target);
                    recipientIds.add(robotAt(target).getID());
                    return null;
                }
                case "setIndicatorString": return null;
                default: throw new AssertionError("Unsupported controller operation: " + method.getName());
            }
        }
    }
}
