package battlecats;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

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
import java.util.List;
import org.junit.Test;

/** Acceptance tests for a Baby Rat becoming a Rat King where it stands. */
public class BabyRatTest {
  private static final MapLocation CENTER = new MapLocation(10, 10);

  @Test
  public void becomesARatKingWhenTheEngineAllowsIt() throws Exception {
    // SPEC: A Baby Rat can become a Rat King.
    // VALUE: The rat upgrades through becomeRatKing and pays exactly 50 cheese.
    // SCENARIO: Seven allied Baby Rats including this one fill an open 3x3 on round 100.
    // PREVENTS: Calling the spawn API, which only Rat Kings may use, so no king ever forms.
    World world = validWorld();

    new BabyRat(1).takeTurn(world.rc);

    assertEquals(1, world.upgrades);
    assertEquals(400 - GameConstants.RAT_KING_UPGRADE_CHEESE_COST, world.cheese);
  }

  @Test
  public void waitsWhileTheEngineRefusesTheUpgrade() throws Exception {
    // SPEC: The engine decides whether this 3x3 is legal (rats, terrain, cats, kings, cap).
    // VALUE: A refused upgrade spends nothing and the rat carries on with its turn.
    // SCENARIO: Only six allied Baby Rats occupy the square.
    // PREVENTS: Promoting in an illegal square or duplicating the engine's rules locally.
    World world = validWorld();
    world.robots.remove(world.robots.size() - 1);

    new BabyRat(1).takeTurn(world.rc);

    assertEquals(0, world.upgrades);
    assertEquals(400, world.cheese);
  }

  @Test
  public void twoEarlyPromotionsAreRecordedAndAThirdIsRejected() throws Exception {
    int[] shared = validWorld().shared;
    for (int attempt = 1; attempt <= 3; attempt++) {
      World world = validWorld();
      System.arraycopy(shared, 0, world.shared, 0, shared.length);
      new BabyRat(attempt).takeTurn(world.rc);
      assertEquals(attempt <= 2 ? 1 : 0, world.upgrades);
      assertEquals(Math.min(attempt, 2), world.shared[8]);
      shared = world.shared;
    }
  }

  @Test
  public void legacyPromotionFlagCountsAsOneEarlyPromotion() throws Exception {
    World world = validWorld();
    world.shared[3] = 1;
    new BabyRat(1).takeTurn(world.rc);
    assertEquals(1, world.upgrades);
    assertEquals(2, world.shared[8]);
  }

  @Test
  public void promotesOnlyWhileAKingRecentlyReportedSurplusIncome() throws Exception {
    // SPEC: Team policy: promote only while a king's recent income could feed another king.
    // VALUE: The rat promotes on a fresh report and stays a worker without one or on a stale one.
    // SCENARIO: The king's two-round report stamp is missing, 0, 2 or 4 rounds old, or from
    // a later round.
    // PREVENTS: An extra king starving the team on poor maps such as minimaze.
    Object[][] cases = {
      {"no report", null, 0},
      {"reported this round", 100, 1},
      {"reported two rounds ago", 98, 1},
      {"reported four rounds ago", 96, 0},
      {"stamp from a later round", 104, 0},
    };
    for (Object[] c : cases) {
      World world = validWorld();
      world.shared[4] = 0;
      if (c[1] != null) {
        world.fundPromotionAt((int) c[1]);
      }

      new BabyRat(1).takeTurn(world.rc);

      assertEquals((String) c[0], (int) c[2], world.upgrades);
    }
  }

  @Test
  public void promotionPolicyStopsAfterRound1200AndKeepsTheSpendingReserve() throws Exception {
    // SPEC: Team policy, not engine rules: no promotion after round 1200, and the upgrade
    // must leave the 300-cheese spending reserve because each king eats food every round.
    Object[][] cases = {
      {"round 1200", 1200, 350, 1},
      {"round 1201", 1201, 400, 0},
      {"exactly the reserve after paying", 100, 350, 1},
      {"one below the reserve after paying", 100, 349, 0},
    };
    for (Object[] c : cases) {
      World world = validWorld();
      world.round = (int) c[1];
      world.cheese = (int) c[2];
      world.fundPromotionAt(world.round);

      new BabyRat(1).takeTurn(world.rc);

      assertEquals((String) c[0], (int) c[3], world.upgrades);
    }
  }

  @Test
  public void anExplorerDigsDirtOnTheWayToItsWaypoint() throws Exception {
    // SPEC: A worker with no cheese in sight explores toward a waypoint and may clear dirt.
    // VALUE: The dirt tile toward the waypoint is removed; on pipes our king starts in a
    // dirt-walled pocket with no mine, and workers that never dug starved it.
    // SCENARIO: The king is in view, no cheese is visible and dirt blocks the first step.
    World world = new World();
    world.robots.add(robot(UnitType.RAT_KING, Team.A, new MapLocation(20, 20)));
    MapLocation waypoint = new Navigation(1).explorationTarget(world.rc);
    MapLocation blocked = CENTER.add(CENTER.directionTo(waypoint));
    world.dirt.add(blocked);

    new BabyRat(1).takeTurn(world.rc);

    assertEquals(List.of(blocked), world.dug);
  }

  @Test
  public void bitesAnAdjacentEnemyRatOnlyAfterCooperationAndFacesItFirst() throws Exception {
    // SPEC: Biting an enemy during cooperation is a backstab; after it, workers fight back.
    // VALUE: The worker bites only outside cooperation, turning toward an enemy behind it when
    // it can, and never bites when it cannot face the target.
    MapLocation ahead = CENTER.add(Direction.NORTH);
    MapLocation behind = CENTER.add(Direction.SOUTH);
    Object[][] cases = {
      {"cooperation", true, true, ahead, null},
      {"enemy ahead", false, false, ahead, ahead},
      {"enemy behind, can turn", false, true, behind, behind},
      {"enemy behind, cannot turn", false, false, behind, null},
    };
    for (Object[] c : cases) {
      World world = new World();
      world.cooperation = (boolean) c[1];
      world.turnable = (boolean) c[2];
      world.robots.add(robot(UnitType.BABY_RAT, Team.B, (MapLocation) c[3]));

      new BabyRat(1).takeTurn(world.rc);

      MapLocation expected = (MapLocation) c[4];
      assertEquals((String) c[0], expected == null ? List.of() : List.of(expected), world.bites);
    }
  }

  @Test
  public void fightsWhenNotOutnumberedAndFallsBackToTheKingOtherwise() throws Exception {
    // SPEC: After a betrayal, empty workers fight when visible allies match visible enemies, and
    // fall back toward the king when outnumbered or at 30 health or less.
    // VALUE: The chosen behaviour shows in the indicator; without a known king an outnumbered
    // worker keeps working, and nothing changes during cooperation.
    Object[][] cases = {
      {"one enemy, alone", 1, 0, 100, true, "FIGHT"},
      {"three enemies, alone", 3, 0, 100, true, "FALL BACK"},
      {"three enemies, two allies", 3, 2, 100, true, "FIGHT"},
      {"one enemy, badly hurt", 1, 0, 30, true, "FALL BACK"},
      {"one enemy, just above the fall-back health", 1, 0, 31, true, "FIGHT"},
      {"one enemy, badly hurt, still scanning for home", 1, 0, 30, false, null},
      {"three enemies, no king known", 3, 0, 100, false, null},
      {"cooperation", 1, 0, 100, true, null},
    };
    for (Object[] c : cases) {
      World world = new World();
      world.cooperation = c[0].equals("cooperation");
      world.health = (int) c[3];
      if ((boolean) c[4]) {
        world.robots.add(robot(UnitType.RAT_KING, Team.A, new MapLocation(20, 20)));
      }
      for (int i = 0; i < (int) c[1]; i++) {
        world.robots.add(robot(UnitType.BABY_RAT, Team.B, new MapLocation(9 + i, 14)));
      }
      for (int i = 0; i < (int) c[2]; i++) {
        world.robots.add(robot(UnitType.BABY_RAT, Team.A, new MapLocation(9 + i, 12)));
      }

      new BabyRat(1).takeTurn(world.rc);

      String chosen = world.indicators.stream()
          .filter(text -> text.startsWith("FIGHT") || text.startsWith("FALL BACK"))
          .map(text -> text.startsWith("FIGHT") ? "FIGHT" : "FALL BACK")
          .findFirst().orElse(null);
      assertEquals((String) c[0], c[5], chosen);
    }
  }

  @Test
  public void turnsAroundOnlyWhenHurtByAnAttackerItCannotSee() throws Exception {
    // SPEC: A 90-degree cone hides attackers behind us; a visible cat or enemy explains damage.
    // VALUE: Hurt with nothing hostile in view, the worker turns to face the other way;
    // otherwise it keeps its facing. Movement is not ready, so nothing else turns it.
    Object[][] cases = {
      {"hurt, nothing hostile in view", false, false, 90, Direction.SOUTH},
      {"not hurt", false, false, 100, Direction.NORTH},
      {"hurt during cooperation", true, false, 90, Direction.NORTH},
      {"hurt with a cat in view", false, true, 90, Direction.NORTH},
    };
    for (Object[] c : cases) {
      World world = new World();
      world.round = 101;
      world.turnable = true;
      world.cooperation = (boolean) c[1];
      world.robots.add(robot(UnitType.RAT_KING, Team.A, new MapLocation(20, 20)));
      if ((boolean) c[2]) {
        world.robots.add(robot(UnitType.CAT, Team.NEUTRAL, new MapLocation(10, 18)));
      }
      BabyRat rat = new BabyRat(1);
      rat.takeTurn(world.rc);
      world.facing = Direction.NORTH;
      world.health = (int) c[3];

      rat.takeTurn(world.rc);

      assertEquals((String) c[0], c[4], world.facing);
    }
  }

  @Test
  public void latePromotionIgnoresIncomeAndTheOnePerGameLimitButKeepsUpkeep() throws Exception {
    // SPEC: From round 1850 a second king is worth points; the engine still caps kings at two.
    // VALUE: With an earlier promotion recorded and no income report, a rat still promotes if
    // the bank covers the upgrade plus two kings' upkeep to round 2000.
    Object[][] cases = {
      {"round 1849 uses the early policy", 1849, 2000, 0},
      {"round 1900, upkeep covered", 1900, 50 + 4 * 100, 1},
      {"round 1900, one short", 1900, 50 + 4 * 100 - 1, 0},
      {"round 1990, small bank", 1990, 50 + 4 * 10, 1},
    };
    for (Object[] c : cases) {
      World world = validWorld();
      world.shared[3] = 1; // an earlier promotion
      world.shared[4] = 0; // no income report
      world.round = (int) c[1];
      world.cheese = (int) c[2];

      new BabyRat(1).takeTurn(world.rc);

      assertEquals((String) c[0], (int) c[3], world.upgrades);
      if (world.upgrades == 1) {
        assertEquals((String) c[0], 2, world.shared[3]);
      }
    }
  }

  @Test
  public void workersRallyOnlyWhenALateKingCanForm() throws Exception {
    // SPEC: From round 1850 workers gather at the king's published square to form a second king.
    // VALUE: They gather only when the bank pays for it, no second king is alive and a square is
    // published; otherwise they keep collecting, as the engine would refuse the promotion.
    int funded = 50 + 4 * 100;
    Object[][] cases = {
      {"all conditions met", 1900, funded, true, false, true},
      {"before the window", 1849, funded, true, false, false},
      {"bank one short", 1900, funded - 1, true, false, false},
      {"no square published", 1900, funded, false, false, false},
      {"second king alive", 1900, funded, true, true, false},
    };
    for (Object[] c : cases) {
      World world = new World();
      world.round = (int) c[1];
      world.cheese = (int) c[2];
      if ((boolean) c[3]) {
        world.shared[5] = CENTER.x + 4;
        world.shared[6] = CENTER.y + 1;
      }
      if ((boolean) c[4]) {
        world.shared[7] = world.round / 2 + 1;
      }

      new BabyRat(1).takeTurn(world.rc);

      boolean rallied = world.indicators.stream().anyMatch(text -> text.startsWith("RALLY"));
      assertEquals((String) c[0], (boolean) c[5], rallied);
    }
  }

  private static World validWorld() {
    World world = new World();
    world.fundPromotionAt(world.round);
    // Six neighbors plus this rat make the engine's seven.
    int[][] offsets = {{-1, -1}, {0, -1}, {1, -1}, {-1, 0}, {1, 0}, {-1, 1}};
    for (int i = 0; i < offsets.length; i++) {
      world.robots.add(robot(UnitType.BABY_RAT, Team.A,
          new MapLocation(CENTER.x + offsets[i][0], CENTER.y + offsets[i][1])));
    }
    return world;
  }

  private static RobotInfo robot(UnitType type, Team team, MapLocation location) {
    return new RobotInfo(100 + location.x + location.y, team, type, type.health, location,
        Direction.NORTH, 0, 0, null);
  }

  private static final class World implements InvocationHandler {
    final RobotController rc = (RobotController) Proxy.newProxyInstance(
        RobotController.class.getClassLoader(), new Class<?>[] {RobotController.class}, this);
    final List<RobotInfo> robots = new ArrayList<>();
    final java.util.Set<MapLocation> walls = new java.util.HashSet<>();
    final java.util.Set<MapLocation> dirt = new java.util.HashSet<>();
    final List<MapLocation> dug = new ArrayList<>();
    final int[] shared = new int[64];
    int cheese = 400;
    int round = 100;
    int upgrades;
    boolean cooperation;
    boolean turnable;
    Direction facing = Direction.NORTH;
    final List<MapLocation> bites = new ArrayList<>();
    final List<String> indicators = new ArrayList<>();
    int health = 100;

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) {
      String name = method.getName();
      switch (name) {
        case "getLocation": return CENTER;
        case "getTeam": return Team.A;
        case "getType": return upgrades > 0 ? UnitType.RAT_KING : UnitType.BABY_RAT;
        case "readSharedArray": return shared[(Integer) args[0]];
        case "writeSharedArray":
          assertTrue("Only rat kings can write to the shared array", upgrades > 0);
          shared[(Integer) args[0]] = (Integer) args[1];
          return null;
        case "getRoundNum": return round;
        case "getMapWidth":
        case "getMapHeight": return 30;
        case "getRawCheese": return 0;
        case "getGlobalCheese": return cheese;
        case "getAllCheese": return cheese;
        case "isBeingCarried":
        case "isBeingThrown": return false;
        case "canTurn": return turnable;
        case "isCooperation": return cooperation;
        case "turn": facing = (Direction) args[0]; return null;
        case "canAttack": return canBite((MapLocation) args[0]);
        case "attack":
          assertTrue("Bite must be legal", canBite((MapLocation) args[0]));
          bites.add((MapLocation) args[0]);
          return null;
        case "isActionReady": return true;
        case "getActionCooldownTurns": return 0;
        case "senseNearbyRobots": return robots.toArray(new RobotInfo[0]);
        case "senseNearbyMapInfos": return mapInfos();
        case "canSenseLocation": return true;
        case "senseMapInfo": return info((MapLocation) args[0]);
        case "canBuildRat":
        case "buildRat":
          throw new AssertionError("Only rat kings can spawn other rats");
        case "canBecomeRatKing": return engineAllowsUpgrade();
        case "becomeRatKing":
          assertTrue("Upgrade must be legal", engineAllowsUpgrade());
          upgrades++;
          cheese -= GameConstants.RAT_KING_UPGRADE_CHEESE_COST;
          return null;
        case "getDirection": return facing;
        case "getHealth": return health;
        case "setIndicatorString": indicators.add((String) args[0]); return null;
        case "canRemoveDirt": return dirt.contains((MapLocation) args[0]);
        case "removeDirt":
          assertTrue("Only dirt can be removed", dirt.remove((MapLocation) args[0]));
          dug.add((MapLocation) args[0]);
          return null;
        case "getID": return 1;
        default: return defaultValue(method.getReturnType());
      }
    }

    /** The engine's rules for this fixture: seven allied Baby Rats in the 3x3 counting this one. */
    /** Writes the king's income report as KingSignal stamps it on the given round. */
    void fundPromotionAt(int reportRound) {
      shared[4] = reportRound / 2 + 1;
    }

    /** Engine rule for this fixture: adjacent, and inside the 90-degree cone we face. */
    private boolean canBite(MapLocation target) {
      Direction toward = CENTER.directionTo(target);
      return CENTER.distanceSquaredTo(target) <= 2 && !CENTER.equals(target)
          && (toward == facing || toward == facing.rotateLeft() || toward == facing.rotateRight());
    }

    private boolean engineAllowsUpgrade() {
      if (upgrades > 0 || cheese < GameConstants.RAT_KING_UPGRADE_CHEESE_COST) {
        return false;
      }
      int rats = 1;
      for (RobotInfo robot : robots) {
        MapLocation at = robot.getLocation();
        boolean inSquare = Math.abs(at.x - CENTER.x) <= 1 && Math.abs(at.y - CENTER.y) <= 1;
        if (inSquare && robot.getTeam() == Team.A && robot.getType() == UnitType.BABY_RAT) {
          rats++;
        }
      }
      return rats >= 7;
    }

    private MapInfo[] mapInfos() {
      List<MapInfo> infos = new ArrayList<>();
      for (int x = CENTER.x - 1; x <= CENTER.x + 1; x++) {
        for (int y = CENTER.y - 1; y <= CENTER.y + 1; y++) {
          infos.add(info(new MapLocation(x, y)));
        }
      }
      return infos.toArray(new MapInfo[0]);
    }

    private MapInfo info(MapLocation location) {
      boolean wall = walls.contains(location);
      boolean isDirt = dirt.contains(location);
      return new MapInfo(location, !wall && !isDirt, null, wall, isDirt, 0, TrapType.NONE, false);
    }

    private static Object defaultValue(Class<?> type) {
      if (!type.isPrimitive()) return null;
      if (type == boolean.class) return false;
      if (type == int.class) return 0;
      if (type == long.class) return 0L;
      if (type == float.class) return 0F;
      if (type == double.class) return 0D;
      if (type == byte.class) return (byte) 0;
      if (type == short.class) return (short) 0;
      if (type == char.class) return (char) 0;
      return null;
    }
  }
}
