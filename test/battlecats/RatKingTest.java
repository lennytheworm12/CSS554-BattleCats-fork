package battlecats;

import battlecode.common.Direction;
import battlecode.common.GameConstants;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.Team;
import battlecode.common.TrapType;
import battlecode.common.UnitType;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Minimal acceptance coverage for the rat king's evasion helpers. */
public class RatKingTest {
    private static final MapLocation KING = new MapLocation(10, 10);
    private static final MapLocation CAT_WEST = new MapLocation(7, 10);
    private static final MapLocation ALLY_NEAR = new MapLocation(10, 11);
    private static final MapLocation ALLY_FAR = new MapLocation(15, 15);

    /* SPEC: With eight or more babies, spawning preserves the food reserve.
       VALUE: No rat is spawned when the purchase would breach the reserve.
       SCENARIO: The bank contains exactly the reserve plus less than the rat cost; the 30-cheese
       price means eight to eleven babies are alive, above the rebuild band.
       PREVENTS: Spending food needed for king survival. */
    @Test public void spawnRatRejectsPurchaseBelowFoodReserve() throws Exception {
        World world = world();
        world.bank = 329;
        world.ratCost = 30;

        new RatKing().takeTurn(world.rc);

        assertEquals(0, world.births);
        assertEquals(329, world.bank);
    }

    /* SPEC: With fewer than eight babies, the king may spend down to a 100-food floor.
       VALUE: One rat is bought from a mid-reserve bank; a bank below the floor buys none.
       SCENARIO: The lowest rat prices signal that few workers remain.
       PREVENTS: A king starving on its reserve with no workers to bring food. */
    @Test public void spawnRatRebuildsBelowReserveWhenAlmostNoWorkersRemain() throws Exception {
        int[][] cases = {{265, 1, 255}, {110, 1, 100}, {109, 0, 109}};
        for (int[] c : cases) {
            World world = world();
            world.bank = c[0];
            world.ratCost = 10;

            new RatKing().takeTurn(world.rc);

            assertEquals("births at bank " + c[0], c[1], world.births);
            assertEquals("bank after " + c[0], c[2], world.bank);
        }
    }

    /* SPEC: An eligible king spawns at most one rat per turn.
       VALUE: One build occurs and its cost is deducted.
       SCENARIO: The bank covers the rat cost while preserving the reserve and a tile is available.
       PREVENTS: Missing a valid birth or overspending in one turn. */
    @Test public void spawnRatBuildsOneRatWhenAffordable() throws Exception {
        World world = world();
        world.bank = 310;
        world.ratCost = 10;

        new RatKing().takeTurn(world.rc);

        assertEquals(1, world.births);
        assertEquals(300, world.bank);
    }

    /* SPEC: Spawning requires a legal adjacent location.
       VALUE: No rat is spawned when every candidate tile is unavailable.
       SCENARIO: The bank is sufficient but the only candidate cannot be built on.
       PREVENTS: Attempting an illegal build. */
    @Test public void spawnRatDoesNothingWithoutBuildableLocation() throws Exception {
        World world = world();
        world.bank = 310;
        world.ratCost = 10;
        world.buildable = false;

        new RatKing().takeTurn(world.rc);

        assertEquals(0, world.births);
        assertEquals(310, world.bank);
    }

    @Test
    public void kingPicksUpAdjacentCheeseAndRelocatesTowardVisibleMineWhenSafe() throws Exception {
      // Picked-up cheese sits on KING and west of KING while the mine is east, plus a post-move
      // pile at (12, 10) becomes collectable after stepping east to (11, 10).
      World world = world();
      MapLocation mine = new MapLocation(14, 10);
      MapLocation onKing = KING;
      MapLocation westPile = new MapLocation(9, 10);
      MapLocation postMovePile = new MapLocation(12, 10);
      world.mines.add(mine);
      world.cheese.put(onKing, 10);
      world.cheese.put(westPile, 15);
      world.cheese.put(postMovePile, 20);

      new RatKing().takeTurn(world.rc);

      assertEquals("King moves east toward mine instead of stalling on already-collected tiles",
          new MapLocation(11, 10), world.location);
      assertTrue(world.pickups.contains(onKing));
      assertTrue(world.pickups.contains(westPile));
      assertTrue("Post-move sweep collects pile brought into pickup range",
          world.pickups.contains(postMovePile));
      assertEquals(45, world.bank);
    }

    @Test
    public void kingRespectsMineCampAndHarvestChebyshevBoundaries() throws Exception {
      // Mine at (11, 10) is Chebyshev 1 from KING (10, 10): stay put with no piles or a pile at
      // Chebyshev 4 from mine, but step toward an uncollected pile at Chebyshev 3 from mine.
      World stay = world();
      stay.mines.add(new MapLocation(11, 10));
      stay.cheese.put(new MapLocation(15, 10), 20); // Chebyshev 4 from mine (11, 10)
      new RatKing().takeTurn(stay.rc);
      assertEquals("Ignore edge pile at Chebyshev 4 when already camped at Chebyshev 1",
          KING, stay.location);

      World chase = world();
      chase.mines.add(new MapLocation(11, 10));
      chase.cheese.put(new MapLocation(14, 10), 20); // Chebyshev 3 from mine (11, 10), distSq=16
      new RatKing().takeTurn(chase.rc);
      assertEquals("Step toward uncollected pile within Chebyshev 3 of mine",
          new MapLocation(11, 10), chase.location);
    }

    @Test
    public void kingDigsDirtOnlyWhenDestinationThreeByThreeHasNoWall() throws Exception {
      // Destination center (11, 10) leading edge is x=12, y=9..11.
      World dirtOnly = world();
      dirtOnly.bank = 400;
      dirtOnly.mines.add(new MapLocation(14, 10));
      dirtOnly.blockedMoves = true;
      dirtOnly.dirt.add(new MapLocation(12, 10));
      new RatKing().takeTurn(dirtOnly.rc);
      assertEquals("Digs leading-edge dirt when no wall blocks destination 3x3",
          List.of(new MapLocation(12, 10)), dirtOnly.dug);

      World withWall = world();
      withWall.bank = 400;
      withWall.mines.add(new MapLocation(14, 10));
      withWall.blockedMoves = true;
      withWall.dirt.add(new MapLocation(12, 10));
      withWall.walls.add(new MapLocation(12, 11));
      new RatKing().takeTurn(withWall.rc);
      assertTrue("Must not waste cheese/cooldown digging dirt when a wall also blocks the 3x3",
          withWall.dug.isEmpty());
    }

    @Test
    public void kingSpawnsEmergencyDefenderOnlyAfterBetrayalAgainstEnemyRats() throws Exception {
      World attack = world(enemy(UnitType.BABY_RAT, new MapLocation(8, 10)));
      attack.cooperation = false;
      attack.bank = 200; // Below normal 300 reserve and 800 cap, above 100 rebuild floor.
      attack.ratCost = 40;
      attack.spawnCandidates = new MapLocation[] {
          KING.translate(2, 0), KING.translate(-2, 0)
      };
      new RatKing().takeTurn(attack.rc);
      assertEquals(1, attack.births);
      assertEquals("Spawn closest to attacker on the west", KING.translate(-2, 0), attack.lastBirth);

      World coop = world(enemy(UnitType.BABY_RAT, new MapLocation(8, 10)));
      coop.cooperation = true;
      coop.bank = 200;
      coop.ratCost = 40;
      new RatKing().takeTurn(coop.rc);
      assertEquals("Cooperation must not trigger emergency defense spawning", 0, coop.births);

      World catOnly = world(robot(UnitType.CAT, CAT_WEST, Team.NEUTRAL));
      catOnly.cooperation = false;
      catOnly.bank = 200;
      catOnly.ratCost = 40;
      new RatKing().takeTurn(catOnly.rc);
      assertEquals("Neutral cat alone must not trigger emergency rat-defense spawning",
          0, catOnly.births);
    }

    @Test
    public void kingStillEvadesCatWhenNoEscapePreservesAllyDeliveryRange() throws Exception {
      // Ally to the north at (10, 14): east move (11, 10) has distSq=17 > 9 from the ally.
      World world = world(
          robot(UnitType.CAT, CAT_WEST, Team.NEUTRAL),
          friend(UnitType.BABY_RAT, new MapLocation(10, 14)));
      new RatKing().takeTurn(world.rc);

      assertEquals("King must not freeze and die to preserve ally delivery range", 1, world.moves);
      assertTrue(world.location.distanceSquaredTo(CAT_WEST) > KING.distanceSquaredTo(CAT_WEST));
    }

    @Test
    public void publishesItsFinalLocationAfterEvadingACat() throws Exception {
    World world = world(robot(UnitType.CAT, CAT_WEST, Team.NEUTRAL));

    new RatKing().takeTurn(world.rc);

    assertEquals(1, world.moves);
    assertEquals(world.location.x, world.shared[0]);
    assertEquals(world.location.y, world.shared[1]);
    assertEquals("Round 100 is published in two-round bucket 51", 51, world.shared[2]);
  }

    @Test
    public void onlyOneKingPublishesTheHomeUntilItsSignalLapses() throws Exception {
    // SPEC: With a promoted second king, rats must all be told the same home.
    // SCENARIO: Another king published at (3, 4) on round 100; this king then takes turns.
    // PREVENTS: Two kings overwriting the home each round, so rats split by turn order.
    World world = world();
    world.shared[0] = 3;
    world.shared[1] = 4;
    world.shared[2] = 51;
    RatKing king = new RatKing();

    king.takeTurn(world.rc);
    assertEquals("A fresh signal belongs to the other king", 3, world.shared[0]);

    world.round = 104; // Stamp 51 is four rounds old: the owner stopped publishing.
    king.takeTurn(world.rc);
    assertEquals(world.location.x, world.shared[0]);
    assertEquals(53, world.shared[2]);

    world.shared[0] = 3;
    world.round = 106;
    world.shared[2] = 54;
    king.takeTurn(world.rc);
    assertEquals("The new owner keeps publishing", world.location.x, world.shared[0]);
  }

    @Test
    public void publishesAPassableRallySquareThreeTilesAwayInTheLateGame() throws Exception {
    // SPEC: From round 1850 the king publishes where workers gather to form a second king.
    // VALUE: The centre is three tiles from the king, so its 3x3 never overlaps the king's, and
    // every tile in that 3x3 is passable. Before the window nothing is published.
    World early = world();
    early.round = 1849;
    new RatKing().takeTurn(early.rc);
    assertEquals(0, early.shared[5]);
    assertEquals(0, early.shared[6]);

    World late = world();
    late.round = 1900;
    MapLocation north = KING.translate(0, 3);
    late.walls.add(north.translate(1, 1)); // spoils the first candidate square
    new RatKing().takeTurn(late.rc);
    MapLocation rally = new MapLocation(late.shared[5] - 1, late.shared[6] - 1);
    MapLocation king = late.location;
    assertEquals(3, Math.max(Math.abs(rally.x - king.x), Math.abs(rally.y - king.y)));
    for (int dx = -1; dx <= 1; dx++) {
      for (int dy = -1; dy <= 1; dy++) {
        assertFalse(late.walls.contains(rally.translate(dx, dy)));
      }
    }
  }

    @Test
    public void aKingThatDoesNotOwnTheSignalAnnouncesItselfAsTheSecondKing() throws Exception {
    // SPEC: Workers stop rallying for a late king while a second king is alive.
    // VALUE: A king that sees another king's fresh home signal stamps slot 7 and leaves the home
    // and rally slots alone; the owner does not stamp it.
    World second = world();
    second.round = 1900;
    second.shared[0] = 3;
    second.shared[1] = 4;
    second.shared[2] = 1900 / 2 + 1;
    new RatKing().takeTurn(second.rc);
    assertEquals(1900 / 2 + 1, second.shared[7]);
    assertEquals(3, second.shared[0]);
    assertEquals(0, second.shared[5]);

    World owner = world();
    owner.round = 1900;
    new RatKing().takeTurn(owner.rc);
    assertEquals(0, owner.shared[7]);
  }

    @Test
    public void biteTheWeakestEnemyRatInReachOnlyAfterCooperation() throws Exception {
    // SPEC: After a betrayal the king bites enemy Baby Rats within distance squared 8.
    // VALUE: It picks the weakest one in reach, ignores rats out of reach, and bites nobody
    // during cooperation (that would be our backstab).
    MapLocation near = KING.translate(2, 0);
    MapLocation weakNear = KING.translate(0, 2);
    MapLocation far = KING.translate(4, 0);
    Object[][] cases = {
      {"after betrayal", false, List.of(weakNear)},
      {"cooperation", true, List.of()},
    };
    for (Object[] c : cases) {
      RobotInfo strong = new RobotInfo(201, Team.B, UnitType.BABY_RAT, 100, near,
          Direction.NORTH, 0, 0, null);
      RobotInfo weak = new RobotInfo(202, Team.B, UnitType.BABY_RAT, 40, weakNear,
          Direction.NORTH, 0, 0, null);
      RobotInfo weakest = new RobotInfo(203, Team.B, UnitType.BABY_RAT, 10, far,
          Direction.NORTH, 0, 0, null);
      World world = world(strong, weak, weakest);
      world.cooperation = (boolean) c[1];

      new RatKing().takeTurn(world.rc);

      assertEquals((String) c[0], c[2], world.bites);
    }
  }

    @Test
    public void neutralCatTriggersTheExistingEvasionPolicy() throws Exception {
    World world = world(robot(UnitType.CAT, CAT_WEST, Team.NEUTRAL));

    new RatKing().takeTurn(world.rc);

    assertEquals("The visible neutral cat must trigger an escape move", 1, world.moves);
    assertTrue(world.location.distanceSquaredTo(CAT_WEST) > KING.distanceSquaredTo(CAT_WEST));
  }

    /* SPEC: Enemy threats trigger evasion.
       VALUE: The king moves farther from a sensed cat.
       SCENARIO: An enemy cat is west of the king.
       PREVENTS: Remaining exposed to an enemy attack. */
    @Test public void avoidEnemyThreatsMovesFromEnemyCat() throws Exception {
        World world = world(enemy(UnitType.CAT, CAT_WEST));
        new RatKing().takeTurn(world.rc);
        assertTrue(world.location.distanceSquaredTo(CAT_WEST) > 9);
    }

    /* SPEC: Threat avoidance is inactive without enemy threats.
       VALUE: The king remains stationary.
       SCENARIO: Only a friendly unit is sensed.
       PREVENTS: Unnecessary movement. */
    @Test public void avoidEnemyThreatsDoesNotMoveWithoutEnemyThreats() throws Exception {
        World world = world(friend(UnitType.BABY_RAT, ALLY_NEAR));
        new RatKing().takeTurn(world.rc);
        assertEquals(KING, world.location);
        assertEquals(0, world.moves);
    }

    /* SPEC: Enemy cats and Baby Rats are threats.
       VALUE: Both enemy threat types are returned while friendly units are ignored.
       SCENARIO: The king senses one enemy cat, one enemy Baby Rat, and one friendly Baby Rat.
       PREVENTS: Failing to evade an enemy or evading an ally. */
    @Test public void senseThreatsFiltersByEnemyThreatTypes() throws Exception {
        World world = world(enemy(UnitType.CAT, CAT_WEST),
                enemy(UnitType.BABY_RAT, new MapLocation(8, 10)),
                friend(UnitType.BABY_RAT, ALLY_NEAR));

        List<RobotInfo> threats = senseThreats(world);

        assertEquals(2, threats.size());
        assertTrue(threats.stream().allMatch(robot -> robot.getTeam() == Team.B));
    }

    /* SPEC: Friendly baby-rat allies are discovered.
       VALUE: A nearby friendly baby rat is returned.
       SCENARIO: A friendly baby rat is sensed.
       PREVENTS: Losing valid cheese-delivery allies. */
    @Test public void senseTeamAlliesReturnsFriendlyBabyRats() throws Exception {
        World world = world(friend(UnitType.BABY_RAT, ALLY_NEAR));
        assertEquals(1, findAllies(world).size());
    }

    /* SPEC: Invalid units are excluded from the ally list.
       VALUE: Enemy baby rats and non-baby units are rejected.
       SCENARIO: An enemy baby rat and enemy cat are sensed.
       PREVENTS: Maintaining delivery range to the wrong unit. */
    @Test public void senseTeamAlliesRejectsInvalidAllies() throws Exception {
        World world = world(enemy(UnitType.BABY_RAT, ALLY_NEAR), enemy(UnitType.CAT, ALLY_FAR));
        assertTrue(findAllies(world).isEmpty());
    }

    /* SPEC: Nearby allies are within delivery range.
       VALUE: A legal transfer tile is accepted.
       SCENARIO: The candidate is adjacent to a friendly baby rat.
       PREVENTS: Rejecting valid cheese delivery. */
    @Test public void withinDeliveryRangeAcceptsNearbyAlly() throws Exception {
        World world = world();
        assertTrue(withinDeliveryRange(world, new MapLocation(11, 10),
                Collections.singletonList(friend(UnitType.BABY_RAT, ALLY_NEAR))));
    }

    /* SPEC: Distant allies are outside delivery range.
       VALUE: An invalid transfer tile is rejected.
       SCENARIO: The candidate is far from the friendly baby rat.
       PREVENTS: Claiming delivery is possible when it is not. */
    @Test public void withinDeliveryRangeRejectsDistantAlly() throws Exception {
        World world = world();
        assertFalse(withinDeliveryRange(world, KING,
                Collections.singletonList(friend(UnitType.BABY_RAT, ALLY_FAR))));
    }

    /* SPEC: Threat vision identifies visible tiles.
       VALUE: A tile in front of an enemy cat is visible.
       SCENARIO: The candidate is east of an east-facing cat.
       PREVENTS: Failing to evade a visible threat. */
    @Test public void isInThreatVisionAcceptsVisibleTile() throws Exception {
        assertTrue(isInThreatVision(new MapLocation(10, 10), enemy(UnitType.CAT, CAT_WEST)));
    }

    /* SPEC: Threat vision rejects distant tiles.
       VALUE: A tile outside the cone is not visible.
       SCENARIO: The candidate is far from the enemy cat.
       PREVENTS: Evasion from non-threatening locations. */
    @Test public void isInThreatVisionRejectsDistantTile() throws Exception {
        assertFalse(isInThreatVision(new MapLocation(0, 0), enemy(UnitType.CAT, CAT_WEST)));
    }

    /* SPEC: Safety scoring rewards distance from threats.
       VALUE: A farther candidate receives a higher score for the same threat.
       SCENARIO: Two candidates are evaluated against one enemy Baby Rat.
       PREVENTS: Selecting a closer location when no stronger safety constraint applies. */
    @Test public void scoreLocationCandidateBySafetyPrefersFartherCandidate() throws Exception {
        RobotInfo threat = enemy(UnitType.BABY_RAT, new MapLocation(8, 10));

        assertTrue(scoreLocationCandidateBySafety(new MapLocation(12, 10),
                Collections.singletonList(threat))
                > scoreLocationCandidateBySafety(new MapLocation(10, 10),
                Collections.singletonList(threat)));
    }

    /** Invokes the private ally-sensing method through the test controller. */
    @SuppressWarnings("unchecked")
    private static List<RobotInfo> findAllies(World world) throws Exception {
        Method method = RatKing.class.getDeclaredMethod("senseTeamAllies", RobotController.class);
        method.setAccessible(true);
        return (List<RobotInfo>) method.invoke(new RatKing(), world.rc);
    }
    /** Invokes the private threat-sensing method through the test controller. */
    @SuppressWarnings("unchecked")
    private static List<RobotInfo> senseThreats(World world) throws Exception {
        Method method = RatKing.class.getDeclaredMethod("senseThreats", RobotController.class);
        method.setAccessible(true);
        return (List<RobotInfo>) method.invoke(new RatKing(), world.rc);
    }
    /** Invokes the private delivery-range predicate. */
    private static boolean withinDeliveryRange(
            World world, MapLocation location, List<RobotInfo> allies) throws Exception {
        Method method = RatKing.class.getDeclaredMethod(
                "teamAlliesWithinDeliveryRange", MapLocation.class, List.class);
        method.setAccessible(true);
        return (Boolean) method.invoke(new RatKing(), location, allies);
    }
    /** Invokes the private threat-vision predicate. */
    private static boolean isInThreatVision(MapLocation location, RobotInfo threat)
            throws Exception {
        Method method = RatKing.class.getDeclaredMethod(
                "locationCandidateIsInThreatVision", MapLocation.class, RobotInfo.class);
        method.setAccessible(true);
        return (Boolean) method.invoke(new RatKing(), location, threat);
    }
    private static long scoreLocationCandidateBySafety(MapLocation location, List<RobotInfo> threats)
            throws Exception {
        Method method = RatKing.class.getDeclaredMethod(
                "scoreLocationCandidateBySafety", MapLocation.class, List.class);
        method.setAccessible(true);
        return (Long) method.invoke(new RatKing(), location, threats);
    }
    private static RobotInfo enemy(UnitType type, MapLocation location) {
        return robot(type, location, Team.B);
    }

    private static RobotInfo friend(UnitType type, MapLocation location) {
        return robot(type, location, Team.A);
    }

    private static RobotInfo robot(UnitType type, MapLocation location, Team team) {
        return new RobotInfo(
                location.x * 100 + location.y,
                team,
                type,
                1,
                location,
                Direction.EAST,
                0,
                0,
                null);
    }

    private static World world(RobotInfo... robots) {
        World world = new World();
        Collections.addAll(world.robots, robots);
        return world;
    }

    /** Minimal deterministic {@link RobotController} substitute for acceptance tests. */
    private static final class World implements InvocationHandler {
        final RobotController rc;
        final List<RobotInfo> robots = new ArrayList<>();
        MapLocation location = KING;
        int moves;
        int bank;
        int ratCost = 10;
        int births;
        MapLocation lastBirth;
        MapLocation[] spawnCandidates;
        int round = 100;
        boolean buildable = true;
        boolean blockedMoves;
        boolean cooperation = true;
        final List<MapLocation> bites = new ArrayList<>();
        final List<MapLocation> pickups = new ArrayList<>();
        final List<MapLocation> dug = new ArrayList<>();
        final java.util.Map<MapLocation, Integer> cheese = new java.util.HashMap<>();
        final java.util.Set<MapLocation> mines = new java.util.HashSet<>();
        final java.util.Set<MapLocation> dirt = new java.util.HashSet<>();
        final java.util.Set<MapLocation> walls = new java.util.HashSet<>();
        final int[] shared = new int[GameConstants.SHARED_ARRAY_SIZE];
        World() {
            rc = (RobotController)
                    Proxy.newProxyInstance(
                            RobotController.class.getClassLoader(),
                            new Class<?>[] {RobotController.class},
                            this);
        }

        /** Returns deterministic values for the controller methods used by {@link RatKing}. */
        public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case "getLocation": return location;
                case "getMapWidth":
                case "getMapHeight": return 30;
                case "getTeam": return Team.A;
                case "getType": return UnitType.RAT_KING;
                case "getRoundNum": return round;
                case "getGlobalCheese":
                case "getAllCheese":
                    return bank;
                case "getCurrentRatCost": return ratCost;
                case "getAllLocationsWithinRadiusSquared":
                    if (spawnCandidates != null && (Integer) args[1] == 8) {
                        return spawnCandidates;
                    }
                    return new MapLocation[] {location.add(Direction.EAST)};
                case "canBuildRat":
                    return buildable && births == 0 && bank >= ratCost;
                case "buildRat":
                    births++;
                    lastBirth = (MapLocation) args[0];
                    bank -= ratCost;
                    return null;
                case "senseNearbyRobots": {
                    Team requested = args != null && args.length > 1 ? (Team) args[1] : null;
                    return robots.stream()
                            .filter(r -> requested == null || r.getTeam() == requested)
                            .filter(r -> location.distanceSquaredTo(r.getLocation()) <= 100)
                            .toArray(RobotInfo[]::new);
                }
                case "senseNearbyMapInfos": {
                    int maxDistSq = args != null && args.length == 1 ? (Integer) args[0] : 25;
                    List<MapInfo> infos = new ArrayList<>();
                    for (MapLocation m : mines) {
                        if (location.distanceSquaredTo(m) <= maxDistSq) {
                            infos.add(new MapInfo(m, true, null, false, false,
                                    cheese.getOrDefault(m, 0), TrapType.NONE, true));
                        }
                    }
                    for (java.util.Map.Entry<MapLocation, Integer> e : cheese.entrySet()) {
                        if (!mines.contains(e.getKey())
                                && location.distanceSquaredTo(e.getKey()) <= maxDistSq) {
                            infos.add(new MapInfo(e.getKey(), true, null, false, false,
                                    e.getValue(), TrapType.NONE, false));
                        }
                    }
                    return infos.toArray(new MapInfo[0]);
                }
                case "canPickUpCheese": {
                    MapLocation at = (MapLocation) args[0];
                    return cheese.getOrDefault(at, 0) > 0
                            && location.distanceSquaredTo(at) <= 2;
                }
                case "pickUpCheese": {
                    MapLocation at = (MapLocation) args[0];
                    bank += cheese.remove(at);
                    pickups.add(at);
                    return null;
                }
                case "canRemoveDirt": {
                    MapLocation at = (MapLocation) args[0];
                    return dirt.contains(at) && bank >= GameConstants.DIG_DIRT_CHEESE_COST;
                }
                case "removeDirt": {
                    MapLocation at = (MapLocation) args[0];
                    dirt.remove(at);
                    dug.add(at);
                    bank -= GameConstants.DIG_DIRT_CHEESE_COST;
                    return null;
                }
                case "isMovementReady": return true;
                case "canMove": return !blockedMoves;
                case "move": location = location.add((Direction) args[0]); moves++; return null;
                case "readSharedArray": return shared[(Integer) args[0]];
                case "writeSharedArray": shared[(Integer) args[0]] = (Integer) args[1]; return null;
                case "setIndicatorString": return null;
                case "isCooperation": return cooperation;
                case "isActionReady": return true;
                case "canAttack": {
                    MapLocation at = (MapLocation) args[0];
                    return location.distanceSquaredTo(at)
                            <= GameConstants.RAT_KING_ATTACK_DISTANCE_SQUARED;
                }
                case "attack": bites.add((MapLocation) args[0]); return null;
                case "onTheMap": {
                    MapLocation at = (MapLocation) args[0];
                    return at.x >= 0 && at.y >= 0 && at.x < 30 && at.y < 30;
                }
                case "canSenseLocation": return true;
                case "senseMapInfo": {
                    MapLocation at = (MapLocation) args[0];
                    boolean wall = walls.contains(at);
                    boolean isDirt = dirt.contains(at);
                    return new MapInfo(at, !wall && !isDirt, null, wall, isDirt, 0, TrapType.NONE, false);
                }
                default:
                    return method.getReturnType() == boolean.class
                            ? false
                            : method.getReturnType() == int.class ? 0 : null;
            }
        }
    }
}
