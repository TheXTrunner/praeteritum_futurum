# GameTest Guide

This guide maps the registered GameTests and describes the conventions for adding, running, and diagnosing them.

## Run Tests

Run the complete registered suite from the project root:

```powershell
.\gradlew.bat runGameTestServer
```

The GameTest server uses `run-gametest/` for its world and logs. For an interactive run, start the development client with Gradle's `runClient` task and use the vanilla `/test` commands in a test-enabled world:

- `/test run <namespace:test_id>` runs one named test. Copy the full test ID from the log or test output.
- `/test runfailed` reruns tests that failed in the previous run.
- `/test runall` runs all registered tests in the current world.

The `runGameTestServer` Gradle task runs all registered tests; use the in-game commands when narrowing a failure to one test or a nearby group.

## Reading Failures

- Check the failed test ID and its assertion text in the run output or `run-gametest/logs/`; `debug.log` includes the detailed test failure context.
- `failedModuleCleanupDoesNotPreventOtherCleanups` deliberately logs `Expected cleanup failure for regression test` while verifying cleanup continues. That expected error log is not itself a failed GameTest; use the final required-test summary to determine the run result.

## AI and Pathfinding Tests

- `ApiaryModuleGameTests.apiaryStoresBeeAtConfiguredOpenFace` calls the Apiary entrance handler directly at a known-valid entrance. It checks the deterministic storage contract without depending on flight timing.
- `ApiaryModuleGameTests.returningBeeNavigatesToOpenApiaryFace` intentionally exercises vanilla Bee AI. It can fail if the Bee does not select or continue its hive goal, cannot make progress through the cleared corridor, loses its returning-home state, or has not reached the entrance within 200 ticks. The failure message includes its position, home, nectar/home intent, and current path target; check those values and the route before treating a timeout as a storage regression. It runs in its own `apiaryBeeNavigation` batch to avoid concurrent AI tests interfering.
- `FeederModuleGameTests.attractsCowToConfiguredFace` and `stopsLuringCowWhenSpeciesIsDeselected` inspect the Cow's navigation target after a Feeder tick. Their test Cows have AI disabled so an earlier automatic module tick cannot move one into feeding range before the assertion; navigation path creation is still invoked directly. A null or unexpected target now points to pathfinding, a changed route/floor in the fixture, or a link/species setting issue. Both tests use separate batches; inspect their reported attraction state and confirm the test corridor is clear before changing module behavior.
- For an intermittent AI failure, rerun only that test with `/test run <namespace:test_id>` and compare the reported target/position across runs. Keep direct module-contract tests deterministic, and reserve real entity movement/pathfinding for explicitly named integration tests.

## Test Layout

| Area | Source location | Coverage |
|---|---|---|
| Blueprints | `gametest/blueprint/BlueprintItemGameTests.java` | Blueprint capture, placement, and stored-state rules |
| Machine framework | `gametest/machine/` | Machine state, layout, lifecycle, and Yool behavior |
| Machine menus | `gametest/machine/ModuleMenuProviderGameTests.java` | Module menu context, permissions, setting validation, Filter clicks, sampling, and drag behavior |
| Module overview | `gametest/machine/ModuleSummaryTooltipGameTests.java` | Overview summaries and module tooltip state |
| General modules | `gametest/modules/` | Processing, logistics, I/O entities, Apiary, Forester, Feeder, and Grinder behavior |
| Tank and fluid handling | `gametest/modules/TankModuleGameTests.java` | Bank distribution and persistence, fluid filters and containers, Siphon actions, capability access, I/O, and transfer recovery |
| Ejection | `gametest/modules/` | Dispensing interactions, redstone behavior, route filters, and buffered catch returns |
| Block Manipulator | `gametest/modules/blockmanipulator/` | Placement, breaking, redstone pulse control, and edge cases |
| Redstone | `gametest/modules/redstone/` | Circuit components, boundary I/O, machine integration, comparators, observers, and piston control |
| Piston movement | `gametest/piston/` | Machine movement, abort conditions, chunk unloads, and data preservation |

`TankModuleGameTests` is intentionally kept as one subsystem suite because its scenarios share Tank setup and cover related storage, container, and transfer contracts. Section comments divide the test methods by behavior; avoid splitting it only to reduce line count. `RedstoneBoundaryInputSmokeTest.java` is a legacy filename for a multi-test boundary-I/O integration suite; its tests share the `redstonePortIsolation` batch.

Test structure templates live in `src/main/resources/data/praeteritum_futurum/structure/`. Most tests use the shared `ruined_outpost` template and construct their scenario in the test method; tests with special space or loading requirements use a dedicated template or fixture.

## Registration and Naming

- Register every GameTest suite class in `PraeteritumFuturumMod.registerGameTests`. NeoForge also supports `@GameTestHolder`; this project uses one central event list so registration is easy to audit.
- Specify `templateNamespace` on each `@GameTest` method registered through the event.
- Name tests after the behavior and expected outcome, such as `ioPullsFromChestMinecart` or `yoolSkipsUnsupportedWallTorchOrientations`.
- Keep each test focused on one contract. Split a large suite when it mixes distinct subsystems or makes relevant scenarios hard to find, not just because the file has grown.
- Give failure messages the expected behavior and, when practical, the actual value and relevant position or configuration. For asynchronous checks, include enough state to tell setup, target selection, and timing failures apart.
- Use a descriptive `batch` for tests that need isolation from nondeterministic AI, remote chunks, or shared global state. Avoid adding batches to ordinary deterministic tests without an isolation reason.

## References

- [NeoForge 1.21.1 GameTests](https://docs.neoforged.net/docs/1.21.1/misc/gametest)