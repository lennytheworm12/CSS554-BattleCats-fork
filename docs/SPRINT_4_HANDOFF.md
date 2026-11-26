# Sprint 4 implementation and handoff

## Start here

Branch `codex/sprint4-scaffold` starts from team main `1cd7d80`, fetched November 26, 2026. Read AGENTS.md, ENGINEERING.md, and CONTRIBUTING.md before changing code. This is a starter implementation. The three-king requirement still needs proof in a release replay.

The original experimental branches and their reports are in the older battlecats checkout. Current team main includes newer worker fallback, king bites, dirt clearing, promotion funding, and late rally behavior. Evaluate new experiments against the recorded main revision.

## Course requirements

The final demo is December 2, 2026. Submit successfully by **December 1 at 8 p.m. Pacific**. Demo length is at most ten minutes. These requirements are transcribed from the course notes checked October 14. Confirm any later course announcements before release.

- Use Baby Rats and Rat Kings, collect and deliver cheese, and bite cats.
- Place all three kinds, Rat Trap, Cat Trap, and Dirt.
- Form at least two new Rat Kings and have at least three Rat Kings alive simultaneously.
- Show unit tests and line coverage strictly above 70%.
- Include a class diagram and solution overview.
- Show complexity results, refactoring progress, a replay of improvements, official scrimmage results and rank, GitHub activity, and the sprint PM's board and final lessons.
- Each sprint has a different PM. Bi Phan was Sprint 2 PM.

Course source https://canvas.pdx.edu/courses/118013/files/17223006?module_item_id=5542276
Submission portal https://submitty-battlecode.online/

## Starter changes

- BabyRat allows two income-funded early promotions instead of one.
- KingSignal uses shared slot 8 for a bounded successful early-promotion count. Slots 0–7 retain the existing home, funding, late rally, and promotion markers. A legacy promotion flag counts as one when slot 8 is zero.
- Promotion still requires the engine's legal formation, fresh funding, and the existing spending reserve. Only a successful upgrade records a promotion.
- The engine restricts forming a third living king after round 1200. Both required promotions must therefore be demonstrated early. The round-1850 rally can only help create a second living king.
- JaCoCo's gate is raised to 71%. The report script lists every method's covered-plus-missed cyclomatic complexity and checks the course's strict 70% boundary.
- Sequential promotion tests exercise the two-promotion cap and the legacy marker. A live match must establish simultaneous survival.

These choices are experimental. Two promotions consume collectors and add upkeep. Shared slot 8 records lifetime promotions, not living kings, and does not arrange workers into a legal formation.

## Continue implementation

1. Run the baseline checks below and record exact commits.
2. Verify three living kings in a replay. If natural grouping does not form two early kings, extend the existing rally mechanism to choose safe early formation sites. Coordinate slots and ownership with KingSignal. Avoid repeatedly collecting workers into an occupied king footprint.
3. Check food after each promotion. Use separate tests for sufficient income, weak income, blocked formations, and a promoted king dying. Revisit food reserves with measurements before tuning them.
4. Audit all three placement actions and cat biting in the final replay. Trace Construction.tryBuild and the existing combat helpers before adding behavior.
5. Generate the complexity CSV, choose a high-complexity method, and refactor it in a separate behavior-preserving commit. Record before/after scope and test results.
6. Update the class diagram below when interfaces change. Capture reports and verified replay round numbers for the final presentation.

## Local commands

Install JDK 21 and Python 3.10 or newer. Use the checked-in Gradle wrapper. Set JAVA_HOME to your JDK folder when needed. Run from this worktree.

```powershell
.\gradlew.bat clean test jacocoTestReport jacocoTestCoverageVerification verify
python tools/sprint4_report.py
git add src test build.gradle tools docs
git commit -m "Describe the focused Sprint 4 change"
.\gradlew.bat sim -PsimPreset=full -PsimCandidate=HEAD -PsimBaseline=upstream/main
.\gradlew.bat zipForSubmit
```

Use ./gradlew on macOS/Linux. Reports are in build/reports/tests/test, build/reports/jacoco/test, and build/reports/sprint4. The submission ZIP must contain a single battlecats folder with RobotPlayer.java and its source files.

Before final comparisons fetch upstream, record its SHA, and inspect the diff. Push working branches to your personal fork, then obtain the separate review required by AGENTS.md before proposing a team PR. The repository simulation reports distinguish points wins and coin flips. Use scripted scenarios for narrow policies and full matches for integration.

## Solution overview and class diagram

RobotPlayer dispatches each turn by current unit type, including after promotion. BabyRat owns collection, return trips, promotion attempts, and its movement state. RatKing owns spawning, safety, food accounting, and publication of home and funding. KingSignal is the shared-memory protocol. FoodBudget makes reserve and growth decisions. Construction and CatTactics own their respective legal action choices.

```mermaid
classDiagram
  RobotPlayer --> BabyRat
  RobotPlayer --> RatKing
  BabyRat --> Navigation
  BabyRat --> KingSignal
  BabyRat --> FoodBudget
  BabyRat --> Construction
  BabyRat --> CatTactics
  RatKing --> KingSignal
  RatKing --> FoodBudget
  RatKing --> CatTactics
  Construction --> FoodBudget
  CatTactics --> FoodBudget
```

## Release evidence to fill

| Evidence | Status |
| --- | --- |
| Exact release SHA and ZIP | Pending |
| Two promotions and three kings alive, replay and round | Pending |
| Rat Trap, Cat Trap, Dirt, cat bite, pickup and delivery replay rounds | Pending |
| Fresh JUnit and coverage reports | Run commands above |
| Complexity CSV and refactoring example | Run report script and record before/after |
| Current official rank and scrimmage results | Pending portal results |
| Sprint 4 PM, board, final reflection | Confirm with team |

## Validation on November 26

The starter behavior commit is 6cf0be7, compared with team main 1cd7d80 using engine 1.2.6. The scaffold passed 133 unit tests with zero failures or errors, the engine verifier, and the 71% gate. JaCoCo recorded 781/806 lines covered (96.90%). The reporting script generated 85 method rows.

Four smoke matches on DefaultSmall and DefaultMedium, both starting sides, finished 2–2 with equal total deliveries (15,040 each). In these four matches, KingsFormed was 0 and PeakKings was 1 for the scaffold in every case. Rat Trap placements were also 0. Cat Trap, Dirt, and cat bites did occur. Early formation and live Rat Trap evidence remain open work. The next useful implementation is an early formation strategy if the engine-legal formation never arises naturally.

Local evidence is matches/sim-20261126-233953-1273f0. Run the seven-map comparison and regenerate all release evidence after behavior changes.
