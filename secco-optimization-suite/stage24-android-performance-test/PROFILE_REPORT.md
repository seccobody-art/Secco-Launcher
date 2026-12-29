# Stage 24 - Android 1.21.11 Test Profiles Report

On-disk profile and test-kit check: **PASS**

Android device runtime: **NOT TESTED**
Performance comparison: **NOT TESTED**

## Profiles

| Profile | Minecraft | Suite | Chunk | Other optimizations | Mods | Status |
|---|---|---|---|---|---|---|
| mc1.21.11-suite-off | 1.21.11 | yes | False | all false | fabric-api 0.141.7+1.21.11, secco-suite 0.1.0 | PASS |
| mc1.21.11-chunk-on | 1.21.11 | yes | True | all false | fabric-api 0.141.7+1.21.11, secco-suite 0.1.0 | PASS |

## Base world

- File: `world/Stage24Base.zip`
- SHA256: `157348550acbb89653f091e730524edd60c97d3d008b38e5e0230bf60cde6ecf`
- Seed: `24012026` (expected 24012026)
- Cheats (`allowCommands`): `True`
- Datapack inside world: `411a4e1bde686ca747f941569d10d59bbcfc345066f0d3d940e685adb85f9b0d`
- Status: **PASS**

## Notes

- Fabric Loader is provided by the launcher version profile; it is not a JAR in mods/.
- Both profiles install only Fabric API and Secco Suite 1.21.11; all optimization modules except chunk are disabled in both.
- The only effective config difference is module.chunk.enabled: false (suite-off) vs true (chunk-on).
- Secco Renderer, Sedium and Sodium files and configs were not read, changed or copied.
- Disk profile checks do not prove device launch or performance. Device results stay NOT TESTED until run on Android.

## Errors

- None
