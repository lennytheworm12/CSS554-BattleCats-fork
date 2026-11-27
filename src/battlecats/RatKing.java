package battlecats;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.Team;
import battlecode.common.UnitType;
import java.util.ArrayList;
import java.util.List;

public class RatKing {

  //PRIVATE VARS
  // Engine rule (GameWorld.spawnCheese, 1.2.6): mines spawn cheese within Chebyshev radius 4
  // (SQ_CHEESE_SPAWN_RADIUS = 4; dx, dy in [-4, 4]).
  // Untuned experiments:
  // - MINE_CAMP_CHEBYSHEV = 1 keeps the mine inside the king's pickup footprint (distSq <= 2)
  //   without requiring exact center alignment (tradeoff vs 0: fewer moves, slightly asymmetric).
  // - MINE_HARVEST_CHEBYSHEV = 3 chases spawned piles near the mine without pulling the king to
  //   the Chebyshev-4 outer edge (tradeoff: leaves edge piles to workers to keep the king safe).
  private static final int MINE_CAMP_CHEBYSHEV = 1;
  private static final int MINE_HARVEST_CHEBYSHEV = 3;
  private final FoodBudget foodBudget = new FoodBudget();
  private int spawned;
  // Set once this king publishes; a second king publishes only after the owner's signal lapses.
  private boolean ownsSignal;
  // Late-game rally centre chosen by this king, reused while it stays passable.
  private MapLocation rally;
  // Nearest visible cheese mine the king relocates next to so it can pick up cheese directly.
  private MapLocation homeMine;

  //PUBLIC METHODS
  /**
   * Runs the king's food accounting, mining, combat, evasion, spawning, and signaling for one
   * turn.
   */
  public void takeTurn(RobotController rc) throws GameActionException {
    foodBudget.observeStart(rc.getGlobalCheese());
    rc.setIndicatorString("KING spawned=" + spawned);
    MapInfo[] mapInfos = (homeMine != null && !rc.isMovementReady())
        ? rc.senseNearbyMapInfos(GameConstants.CHEESE_PICK_UP_RADIUS_SQUARED)
        : rc.senseNearbyMapInfos();
    collectAdjacentCheese(rc, mapInfos);
    if (!biteEnemyRat(rc)) {
      CatTactics.tryBite(rc, rc.senseNearbyRobots(-1, Team.NEUTRAL));
    }
    List<RobotInfo> threats = senseThreats(rc);
    MapLocation beforeMove = rc.getLocation();
    if (!threats.isEmpty()) {
      avoidEnemyThreats(rc, threats);
    } else {
      moveTowardMine(rc, mapInfos);
    }
    if (!rc.getLocation().equals(beforeMove)) {
      collectAdjacentCheese(rc,
          rc.senseNearbyMapInfos(GameConstants.CHEESE_PICK_UP_RADIUS_SQUARED));
    }
    spawnRat(rc, threats);
    if (ownsSignal || !KingSignal.homeIsFresh(rc)) {
      ownsSignal = true;
      KingSignal.publish(rc);
      KingSignal.publishPromotionFunding(rc, foodBudget.canFeedAnotherKing());
      if (rc.getRoundNum() >= BabyRat.LATE_PROMOTION_ROUND) {
        KingSignal.publishRally(rc, chooseRally(rc));
      }
    } else {
      KingSignal.publishSecondKing(rc);
    }
    foodBudget.finishTurn(rc.getGlobalCheese());
  }

  //PRIVATE METHODS
  /**
   * After cooperation ends, bites the weakest enemy rat in reach. Engine rule: a king bites up to
   * distance squared 8 and sees all around; 3mice fights at the mines next to our king, where our
   * 600-health king can thin its workers.
   */
  private boolean biteEnemyRat(RobotController rc) throws GameActionException {
    if (rc.isCooperation() || !rc.isActionReady()) {
      return false;
    }
    RobotInfo target = null;
    for (RobotInfo robot : rc.senseNearbyRobots(
        GameConstants.RAT_KING_ATTACK_DISTANCE_SQUARED, rc.getTeam().opponent())) {
      if (robot.getType() == UnitType.BABY_RAT && rc.canAttack(robot.getLocation())
          && (target == null || robot.getHealth() < target.getHealth())) {
        target = robot;
      }
    }
    if (target == null) {
      return false;
    }
    rc.attack(target.getLocation());
    return true;
  }

  /**
   * Picks the centre of a fully passable 3x3 three tiles from this king, so its square never
   * overlaps the king's own 3x3 (an engine refusal). Keeps a valid choice to avoid re-sensing.
   */
  private MapLocation chooseRally(RobotController rc) throws GameActionException {
    if (rally != null && passableSquare(rc, rally)) {
      return rally;
    }
    MapLocation here = rc.getLocation();
    rally = null;
    for (Direction direction : Direction.allDirections()) {
      if (direction == Direction.CENTER) {
        continue;
      }
      MapLocation centre = here.translate(3 * direction.dx, 3 * direction.dy);
      if (passableSquare(rc, centre)) {
        rally = centre;
        break;
      }
    }
    return rally;
  }

  private static boolean passableSquare(RobotController rc, MapLocation centre)
      throws GameActionException {
    for (int dx = -1; dx <= 1; dx++) {
      for (int dy = -1; dy <= 1; dy++) {
        MapLocation tile = centre.translate(dx, dy);
        if (!rc.onTheMap(tile) || !rc.canSenseLocation(tile)
            || !rc.senseMapInfo(tile).isPassable()) {
          return false;
        }
      }
    }
    return true;
  }

  /**
   * Picks up any cheese within legal king pickup range (zero cooldown, adds directly to global
   * cheese), credits FoodBudget for the harvested cheese, and remembers the closest visible mine.
   */
  private void collectAdjacentCheese(RobotController rc, MapInfo[] infos)
      throws GameActionException {
    if (infos == null) {
      return;
    }
    MapLocation here = rc.getLocation();
    int bestMineDist = homeMine == null ? Integer.MAX_VALUE : here.distanceSquaredTo(homeMine);
    int bankBefore = rc.getGlobalCheese();
    for (MapInfo info : infos) {
      MapLocation loc = info.getMapLocation();
      int dist = here.distanceSquaredTo(loc);
      if (info.hasCheeseMine() && dist < bestMineDist) {
        homeMine = loc;
        bestMineDist = dist;
      }
      if (dist <= GameConstants.CHEESE_PICK_UP_RADIUS_SQUARED
          && info.getCheeseAmount() > 0 && rc.canPickUpCheese(loc)) {
        rc.pickUpCheese(loc);
      }
    }
    int gained = rc.getGlobalCheese() - bankBefore;
    if (gained > 0) {
      foodBudget.recordIncome(gained);
    }
  }

  /**
   * When no threats are visible, relocates next to the remembered cheese mine and nudges toward
   * nearby uncollected mine cheese so the king vacuums piles directly into global cheese.
   */
  private void moveTowardMine(RobotController rc, MapInfo[] infos) throws GameActionException {
    if (homeMine == null || !rc.isMovementReady()) {
      return;
    }
    MapLocation here = rc.getLocation();
    MapLocation target = null;
    if (infos != null) {
      int bestDist = Integer.MAX_VALUE;
      for (MapInfo info : infos) {
        if (info.getCheeseAmount() <= 0) {
          continue;
        }
        MapLocation loc = info.getMapLocation();
        int dist = here.distanceSquaredTo(loc);
        // Tiles within pickup range were already collected by collectAdjacentCheese above.
        if (dist <= GameConstants.CHEESE_PICK_UP_RADIUS_SQUARED) {
          continue;
        }
        if (chebyshevDistance(loc, homeMine) <= MINE_HARVEST_CHEBYSHEV && dist < bestDist) {
          bestDist = dist;
          target = loc;
        }
      }
    }
    if (target == null) {
      if (chebyshevDistance(here, homeMine) <= MINE_CAMP_CHEBYSHEV) {
        return;
      }
      target = homeMine;
    }
    stepToward(rc, here, target);
  }

  private void stepToward(RobotController rc, MapLocation here, MapLocation target)
      throws GameActionException {
    Direction direct = here.directionTo(target);
    if (direct == Direction.CENTER) {
      return;
    }
    Direction[] choices = {direct, direct.rotateLeft(), direct.rotateRight()};
    for (Direction dir : choices) {
      if (rc.canMove(dir)) {
        rc.move(dir);
        return;
      }
    }
    // Clear leading-edge dirt only if no permanent wall or map boundary blocks the destination 3x3.
    if (rc.isActionReady()
        && FoodBudget.canSpend(rc.getGlobalCheese(), GameConstants.DIG_DIRT_CHEESE_COST)) {
      MapLocation nextCenter = here.add(direct);
      MapLocation dirtToDig = null;
      for (int dx = -1; dx <= 1; dx++) {
        for (int dy = -1; dy <= 1; dy++) {
          MapLocation tile = nextCenter.translate(dx, dy);
          // Skip tiles already inside our current 3x3 footprint.
          if (Math.abs(tile.x - here.x) <= 1 && Math.abs(tile.y - here.y) <= 1) {
            continue;
          }
          if (!rc.onTheMap(tile) || !rc.canSenseLocation(tile)) {
            return;
          }
          MapInfo info = rc.senseMapInfo(tile);
          if (info.isWall()) {
            return;
          }
          if (dirtToDig == null && info.isDirt() && rc.canRemoveDirt(tile)) {
            dirtToDig = tile;
          }
        }
      }
      if (dirtToDig != null) {
        rc.removeDirt(dirtToDig);
        if (rc.canMove(direct)) {
          rc.move(direct);
        }
      }
    }
  }

  private static int chebyshevDistance(MapLocation a, MapLocation b) {
    return Math.max(Math.abs(a.x - b.x), Math.abs(a.y - b.y));
  }

  /** Spawns at most one Baby Rat when the food budget permits, facing threats or map center. */
  private void spawnRat(RobotController rc, List<RobotInfo> threats) throws GameActionException {
    if (!rc.isActionReady()) {
      return;
    }
    int globalCheese = rc.getGlobalCheese();
    int ratCost = rc.getCurrentRatCost();
    MapLocation nearestEnemy = nearestEnemyRat(rc, threats);
    boolean underAttack = !rc.isCooperation() && nearestEnemy != null;
    if (!foodBudget.canSpawn(globalCheese, ratCost, underAttack)) {
      return;
    }
    MapLocation here = rc.getLocation();
    MapLocation aim = nearestEnemy != null
        ? nearestEnemy
        : new MapLocation(rc.getMapWidth() / 2, rc.getMapHeight() / 2);
    MapLocation[] locations = rc.getAllLocationsWithinRadiusSquared(here, 8);
    MapLocation best = null;
    int bestDist = Integer.MAX_VALUE;
    for (MapLocation location : locations) {
      if (rc.canBuildRat(location)) {
        int dist = location.distanceSquaredTo(aim);
        if (dist < bestDist) {
          bestDist = dist;
          best = location;
        }
      }
    }
    if (best != null) {
      rc.buildRat(best);
      foodBudget.recordBirth(ratCost);
      spawned++;
    }
  }

  private static MapLocation nearestEnemyRat(RobotController rc, List<RobotInfo> threats) {
    if (threats.isEmpty()) {
      return null;
    }
    Team enemy = rc.getTeam().opponent();
    MapLocation here = rc.getLocation();
    MapLocation closest = null;
    int bestDist = Integer.MAX_VALUE;
    for (RobotInfo threat : threats) {
      if (threat.getTeam() == enemy && threat.getType() == UnitType.BABY_RAT) {
        int dist = here.distanceSquaredTo(threat.getLocation());
        if (dist < bestDist) {
          bestDist = dist;
          closest = threat.getLocation();
        }
      }
    }
    return closest;
  }

  /**
   * Moves to the safest legal adjacent location, preferring tiles that keep delivery range to
   * nearby allies but falling back to the safest legal tile rather than standing still in danger.
   */
  private void avoidEnemyThreats(RobotController rc, List<RobotInfo> threats)
      throws GameActionException {
    if (threats.isEmpty() || !rc.isMovementReady()) {
      return;
    }

    List<RobotInfo> allies = senseTeamAllies(rc);
    MapLocation safestWithAlly = null;
    long safestWithAllyScore = Long.MIN_VALUE;
    MapLocation safestAny = null;
    long safestAnyScore = Long.MIN_VALUE;
    MapLocation here = rc.getLocation();

    MapLocation[] movableLocations = rc.getAllLocationsWithinRadiusSquared(here, 2);
    for (MapLocation location : movableLocations) {
      Direction direction = here.directionTo(location);
      if (direction == Direction.CENTER || !rc.canMove(direction)) {
        continue;
      }
      long score = scoreLocationCandidateBySafety(location, threats);
      if (score > safestAnyScore) {
        safestAnyScore = score;
        safestAny = location;
      }
      if (allies.isEmpty() || teamAlliesWithinDeliveryRange(location, allies)) {
        if (score > safestWithAllyScore) {
          safestWithAllyScore = score;
          safestWithAlly = location;
        }
      }
    }
    MapLocation chosen = safestWithAlly != null ? safestWithAlly : safestAny;
    if (chosen != null) {
      rc.move(here.directionTo(chosen));
    }
  }

  /** Returns nearby cats and enemy Baby Rats that the king should treat as threats. */
  private List<RobotInfo> senseThreats(RobotController rc) throws GameActionException {
    Team enemy = rc.getTeam() == Team.A ? Team.B : Team.A;
    RobotInfo[] sensed = rc.senseNearbyRobots();
    List<RobotInfo> threats = new ArrayList<>();
    for (RobotInfo robot : sensed) {
      if (robot.getType() == UnitType.CAT
              || (robot.getTeam() == enemy && robot.getType() == UnitType.BABY_RAT)) {
        threats.add(robot);
      }
    }
    return threats;
  }

  /** Returns nearby allied Baby Rats that may need to receive delivered cheese. */
  private List<RobotInfo> senseTeamAllies(RobotController rc) throws GameActionException {
    List<RobotInfo> allies = new ArrayList<>();
    for (RobotInfo robot : rc.senseNearbyRobots(-1, rc.getTeam())) {
        if (robot.getType() == UnitType.BABY_RAT) allies.add(robot);
    }
    return allies;
  }

  /** Checks whether a candidate location remains within cheese-delivery range of an ally. */
  private boolean teamAlliesWithinDeliveryRange(MapLocation location, List<RobotInfo> allies) {
      for (RobotInfo ally : allies) {
          if (location.distanceSquaredTo(ally.getLocation())
                  <= GameConstants.CHEESE_TRANSFER_RADIUS_SQUARED) return true;
      }
      return false;
  }

  /** Scores a candidate by rewarding distance from threats and penalizing threat vision. */
  private long scoreLocationCandidateBySafety(MapLocation location, List<RobotInfo> threats) {
    long locationScore = 0;
    for (RobotInfo threat : threats) {
      boolean cat = threat.getType() == UnitType.CAT;
      long priority = cat ? 1_000_000L : 1L;
      if (locationCandidateIsInThreatVision(location, threat)) {
        locationScore -= cat ? 1_000_000_000L : 1_000L;
      }
      locationScore += priority * location.distanceSquaredTo(threat.getLocation());
    }
    return locationScore;
  }

  /** Checks whether a candidate location is within a threat's current vision cone. */
  private boolean locationCandidateIsInThreatVision(MapLocation location, RobotInfo threat) {
    UnitType type = threat.getType();
    MapLocation threatLocation = threat.getLocation();
    Direction threatFacing = threat.getDirection();
    return threatLocation.isWithinDistanceSquared(
        location, type.visionConeRadiusSquared, threatFacing, type.visionConeAngle, false);
  }
}
