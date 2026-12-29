# Stage 20 - Android 1.21.11 Client Test Profiles Report

Overall status (on-disk profiles only): **PASS**

Android device runtime: **NOT TESTED**
Performance comparison: **NOT TESTED**

## Profiles

| Profile | Minecraft | Fabric Loader | Suite | Particle | Mods | Status |
|---|---|---|---|---|---|---|
| mc1.21.11-vanilla | 1.21.11 | 0.20.1 (>= 0.15.0) | no | None | (none) | PASS |
| mc1.21.11-particle-off | 1.21.11 | 0.20.1 (>= 0.15.0) | yes | False | fabric-api 0.141.7+1.21.11, secco-suite 0.1.0 | PASS |
| mc1.21.11-particle-on | 1.21.11 | 0.20.1 (>= 0.15.0) | yes | True | fabric-api 0.141.7+1.21.11, secco-suite 0.1.0 | PASS |

## Notes

- Fabric Loader is provided by the launcher version profile; it is not a JAR in mods/.
- vanilla profile has no mods and no Secco config; particle-off/on have only Fabric API and Secco Suite 1.21.11.
- Secco Renderer, Sedium and Sodium files and configs were not read, changed or copied.
- Disk profile checks do not prove device launch. Device-side tests stay NOT TESTED until run on Android.

## Errors

- None
