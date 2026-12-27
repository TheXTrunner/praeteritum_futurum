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

## Test Layout

| Area | Source location | Coverage |
|---|---|---|
| Blueprints | `gametest/blueprint/` | Blueprint capture, placement, and stored-state rules |
| Machine framework | `gametest/machine/` | Machine state, menus, tooltips, lifecycle, and Yool behavior |
| General modules | `gametest/modules/` | Processing, logistics, I/O entities, Apiary, Forester, Feeder, and Grinder behavior |
| Ejection | `gametest/modules/` | Dispensing interactions, redstone behavior, route filters, and buffered catch returns |
| Block Manipulator | `gametest/modules/blockmanipulator/` | Placement, breaking, redstone pulse control, and edge cases |
| Redstone | `gametest/modules/redstone/` | Circuit components, machine integration, comparators, observers, and piston control |
| Piston movement | `gametest/piston/` | Machine movement, abort conditions, chunk unloads, and data preservation |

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