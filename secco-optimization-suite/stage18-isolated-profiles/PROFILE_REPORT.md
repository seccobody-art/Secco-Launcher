# Stage 18 - Isolated Test Profiles Report

Overall status (on-disk profiles only): **PASS**

Device-side launch and runtime isolation: **NOT TESTED**

## Profiles

| Profile | Minecraft | Fabric Loader | Suite | Particle | Mods | Status |
|---|---|---|---|---|---|---|
| mc1.20.1-vanilla | 1.20.1 | 0.20.1 (>= 0.15.0) | no | n/a | (none) | PASS |
| mc1.20.1-particle-off | 1.20.1 | 0.20.1 (>= 0.15.0) | yes | False | fabric-api 0.92.13+1.20.1, secco-suite 0.1.0 | PASS |
| mc1.20.1-particle-on | 1.20.1 | 0.20.1 (>= 0.15.0) | yes | True | fabric-api 0.92.13+1.20.1, secco-suite 0.1.0 | PASS |
| mc1.21.1-vanilla | 1.21.1 | 0.20.1 (>= 0.15.0) | no | n/a | (none) | PASS |
| mc1.21.1-particle-off | 1.21.1 | 0.20.1 (>= 0.15.0) | yes | False | fabric-api 0.116.19+1.21.1, secco-suite 0.1.0 | PASS |
| mc1.21.1-particle-on | 1.21.1 | 0.20.1 (>= 0.15.0) | yes | True | fabric-api 0.116.19+1.21.1, secco-suite 0.1.0 | PASS |

## Mod list and hashes

### mc1.20.1-vanilla

- Profile dir: `mc1.20.1/vanilla`
- Minecraft: `1.20.1`
- Fabric Loader: `0.20.1` (minimum `0.15.0`)
- Suite expected: `False`
- Particle config value: `None`
- Config sha256: `None`
- Datapack: `secco_test-mc1.20.1.zip` sha256 `5a9598584c44bb73514926a8b674a11e8931d38afa3face6611abbcbe8293fe1`
- Loaded mod jars: none (Fabric Loader only)

### mc1.20.1-particle-off

- Profile dir: `mc1.20.1/particle-off`
- Minecraft: `1.20.1`
- Fabric Loader: `0.20.1` (minimum `0.15.0`)
- Suite expected: `True`
- Particle config value: `false`
- Config sha256: `f62586b6ee8bc3b77fc83bce1dc1c65ed684be66c6f8351c96e7822b2679e37d`
- Datapack: `secco_test-mc1.20.1.zip` sha256 `5a9598584c44bb73514926a8b674a11e8931d38afa3face6611abbcbe8293fe1`
- Loaded mod jars:
  - `fabric-api-0.92.13+1.20.1.jar` id=`fabric-api` version=`0.92.13+1.20.1` sha256=`a3800ddf4f17e659702a3dd3df7cf8422d7362be257bbe56770b530487f682ca`
  - `secco-suite-mc1.20.1-0.1.0.jar` id=`secco-suite` version=`0.1.0` sha256=`264cbaca453c12c0e040e92eadebde02a7c7f178f246098d277e2c0d360dbdcd`

### mc1.20.1-particle-on

- Profile dir: `mc1.20.1/particle-on`
- Minecraft: `1.20.1`
- Fabric Loader: `0.20.1` (minimum `0.15.0`)
- Suite expected: `True`
- Particle config value: `true`
- Config sha256: `34618df737d14b527d22411162149871907b52a51545965471c14e6fde5e8e38`
- Datapack: `secco_test-mc1.20.1.zip` sha256 `5a9598584c44bb73514926a8b674a11e8931d38afa3face6611abbcbe8293fe1`
- Loaded mod jars:
  - `fabric-api-0.92.13+1.20.1.jar` id=`fabric-api` version=`0.92.13+1.20.1` sha256=`a3800ddf4f17e659702a3dd3df7cf8422d7362be257bbe56770b530487f682ca`
  - `secco-suite-mc1.20.1-0.1.0.jar` id=`secco-suite` version=`0.1.0` sha256=`264cbaca453c12c0e040e92eadebde02a7c7f178f246098d277e2c0d360dbdcd`

### mc1.21.1-vanilla

- Profile dir: `mc1.21.1/vanilla`
- Minecraft: `1.21.1`
- Fabric Loader: `0.20.1` (minimum `0.15.0`)
- Suite expected: `False`
- Particle config value: `None`
- Config sha256: `None`
- Datapack: `secco_test-mc1.21.1.zip` sha256 `2b85bf16e8e053e7a85a8e5992859ceb14ef3030cc4cad616bd8a33bf80e4cb8`
- Loaded mod jars: none (Fabric Loader only)

### mc1.21.1-particle-off

- Profile dir: `mc1.21.1/particle-off`
- Minecraft: `1.21.1`
- Fabric Loader: `0.20.1` (minimum `0.15.0`)
- Suite expected: `True`
- Particle config value: `false`
- Config sha256: `f62586b6ee8bc3b77fc83bce1dc1c65ed684be66c6f8351c96e7822b2679e37d`
- Datapack: `secco_test-mc1.21.1.zip` sha256 `2b85bf16e8e053e7a85a8e5992859ceb14ef3030cc4cad616bd8a33bf80e4cb8`
- Loaded mod jars:
  - `fabric-api-0.116.19+1.21.1.jar` id=`fabric-api` version=`0.116.19+1.21.1` sha256=`45eaea339da225d036151f1781566fd57359679f565e4677e040e448617db86d`
  - `secco-suite-mc1.21.1-0.1.0.jar` id=`secco-suite` version=`0.1.0` sha256=`4c239258e2073fcb31310f764788e98f8f5a8d85c1b07f4b329ed93317a0b0b7`

### mc1.21.1-particle-on

- Profile dir: `mc1.21.1/particle-on`
- Minecraft: `1.21.1`
- Fabric Loader: `0.20.1` (minimum `0.15.0`)
- Suite expected: `True`
- Particle config value: `true`
- Config sha256: `34618df737d14b527d22411162149871907b52a51545965471c14e6fde5e8e38`
- Datapack: `secco_test-mc1.21.1.zip` sha256 `2b85bf16e8e053e7a85a8e5992859ceb14ef3030cc4cad616bd8a33bf80e4cb8`
- Loaded mod jars:
  - `fabric-api-0.116.19+1.21.1.jar` id=`fabric-api` version=`0.116.19+1.21.1` sha256=`45eaea339da225d036151f1781566fd57359679f565e4677e040e448617db86d`
  - `secco-suite-mc1.21.1-0.1.0.jar` id=`secco-suite` version=`0.1.0` sha256=`4c239258e2073fcb31310f764788e98f8f5a8d85c1b07f4b329ed93317a0b0b7`

## Isolation checks

- Each profile has its own directory, `mods/`, `config/` and `datapacks/` copies.
- Symlinks and hard links: rejected (0 found).
- Unique file inodes across all profiles: checked.
- Vanilla profiles have no mods and no Secco config.
- Particle OFF and Particle ON differ by one effective config property: `module.particle.enabled`.
  - mc1.20.1: status PASS, 1 effective differing line(s), 1 comment-only difference(s)
  - mc1.21.1: status PASS, 1 effective differing line(s), 1 comment-only difference(s)
- No renderer config file is present in any test profile.
- Existing 157-mod profile, Secco Renderer, Sedium and Sodium files were not touched.
