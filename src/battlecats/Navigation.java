package battlecats;

import battlecode.common.*;
import java.util.Random;

/** Bounded wall-following navigation; uses legal moves rather than a revealed map. */
//Do all environmental logic and 'what's in the rc's vision' here in Navigation


public class Navigation {

    //PUBLIC VARS

    //PRIVATE VARS
    // Experimental bound: long enough to clear walls on maze maps (e.g. minimaze, pipes,
    // safelycontained) before flipping wall-hug direction to escape deep dead ends.
    private static final int MAX_WALL_STEPS = 48;
    private final Random random;
    private boolean clockwise;
    private MapLocation destination;
    private MapLocation waypoint;
    private int waypointRound;
    private boolean followingWall;
    private Direction wallDirection;
    private MapLocation blockedTile;
    private int hitDistance;
    private int wallSteps;


    //PUBLIC METHODS
    public Navigation(int robotId) {
        random = new Random(robotId);
        clockwise = (robotId & 1) == 0;
    }

    public void explore(RobotController rc) throws GameActionException {
        moveToward(rc, explorationTarget(rc));
        // Look around even while waiting for a movement cooldown.
        if (rc.getRoundNum() % 4 == 0 && rc.canTurn()) {
            rc.turn(rc.getDirection().rotateRight().rotateRight());
        }
    }

    /**
     * Returns the current random exploration waypoint, choosing a new one on arrival or after 30
     * rounds. Construction digs toward it, so explorers can leave dirt-walled pockets.
     */
    public MapLocation explorationTarget(RobotController rc) {
        if (
                waypoint == null                                        //there isn't a waypoint set
                || rc.getLocation().distanceSquaredTo(waypoint) <= 2    //we're at the waypoint
                || rc.getRoundNum() - waypointRound >= 30               //we've been trying to get to the waypoint for 30 turns
            ) 
        {
            waypoint = new MapLocation(random.nextInt(rc.getMapWidth()), random.nextInt(rc.getMapHeight()));
            waypointRound = rc.getRoundNum();
        }
        return waypoint;
    }

    public void moveToward(RobotController rc, MapLocation target) throws GameActionException {
        MapLocation here = rc.getLocation();
        if (here.equals(target) || !rc.isMovementReady()) {
            return;
        }
        if (!target.equals(destination)) {
            destination = target;
            followingWall = false;
            blockedTile = null;
            wallSteps = 0;
        }
        // If wall-following ran too long without closing in, flip hug side and retry direct.
        if (followingWall && wallSteps >= MAX_WALL_STEPS) {
            followingWall = false;
            blockedTile = null;
            wallSteps = 0;
            clockwise = !clockwise;
        }
        Direction direct = here.directionTo(target);
        int distance = here.distanceSquaredTo(target);
        // Leave wall-following when strictly closer with a clear direct step, or when the
        // specific tile that triggered wall-following is now visible and clear (temporary robot
        // traffic moved away, or obstacle was dug), or when surrounded by open space (lost wall).
        boolean clearedTemporaryBlock = followingWall
                && rc.canMove(direct)
                && (tileNowClear(rc, blockedTile) || allNeighborsOpen(rc));
        if ((!followingWall || distance < hitDistance || clearedTemporaryBlock)
                && rc.canMove(direct)) {
            followingWall = false;
            blockedTile = null;
            wallSteps = 0;
            step(rc, direct);
            return;
        }
        if (!followingWall) {
            followingWall = true;
            hitDistance = distance;
            wallDirection = direct;
            blockedTile = here.add(direct);
            wallSteps = 0;
        }
        Direction candidate = wallDirection;
        boolean hitMapEdge = false;
        for (int i = 0; i < 8; i++) {
            MapLocation next = here.add(candidate);
            if (!rc.onTheMap(next)) {
                hitMapEdge = true;
            } else if (rc.canMove(candidate)) {
                if (hitMapEdge) {
                    // Bounced off a map boundary while hugging a wall: flip direction so we
                    // route around the opposite side instead of tracing the whole map border.
                    clockwise = !clockwise;
                    followingWall = false;
                    blockedTile = null;
                    wallSteps = 0;
                } else {
                    wallSteps++;
                    wallDirection = clockwise
                            ? candidate.rotateLeft().rotateLeft()
                            : candidate.rotateRight().rotateRight();
                }
                step(rc, candidate);
                return;
            }
            candidate = clockwise ? candidate.rotateRight() : candidate.rotateLeft();
        }
    }

    private static boolean tileNowClear(RobotController rc, MapLocation tile)
            throws GameActionException {
        return tile != null
                && rc.canSenseLocation(tile)
                && rc.senseMapInfo(tile).isPassable()
                && rc.senseRobotAtLocation(tile) == null;
    }

    private static boolean allNeighborsOpen(RobotController rc) {
        for (Direction dir : Direction.allDirections()) {
            if (dir != Direction.CENTER && !rc.canMove(dir)) {
                return false;
            }
        }
        return true;
    }


    //PRIVATE METHODS
    private void step(RobotController rc, Direction direction) throws GameActionException {
        if (rc.canTurn(direction)) {
            rc.turn(direction);
        }
        if (rc.canMove(direction)) {
            rc.move(direction);
        }
    }
}
