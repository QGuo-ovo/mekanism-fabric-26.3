# Building, optional integrations, and releases

> Note: the repository root `README.md` is intentionally kept as the author's short personal/AI-project notice. Detailed build and installation documentation lives here.

## Requirements

- **Minecraft 26.3**, **Java 25** (Zulu/Temurin/Microsoft JDK 25 tested).
- **Fabric Loader 0.20.1+** and **Fabric API 0.167.0+26.3**.
- Gradle wrapper is **Gradle 9.8.2** (`distributionSha256Sum` pinned, `networkTimeout=60000`, `retries=3` configured). Loom resolves to `1.19.7` at the time of writing.

## Prebuilt jars (GitHub Releases)

Download the jars for a release from https://github.com/QGuo-ovo/mekanism-fabric-26.3/releases:

- `mekanism-1.1.1.jar` — core (**required** for everything).
- `mekanismgenerators-1.1.1.jar` — Generators addon (optional, requires core of the same version).
- `mekanismtools-1.1.1.jar` — Tools addon (optional, requires core of the same version).

Put `mekanism-1.1.1.jar`, any desired addons, and Fabric API for 26.3 into `.minecraft/mods` (or the dedicated server's `mods/`). Keep all Mekanism modules on the same version.

Optional host mods are **not required** to launch: JEI (plus MezzConfig at runtime), EMI (**pf-emi** `3.0.0+26.3+fabric` fork was used for development), Jade, WTHIT (plus BadPackets at runtime), CC: Tweaked, and Trinkets Updated are detected when present. They are **never** bundled inside the mod jars.

## Building from a clean clone

The two addons depend on the core jar in their `libs/` folder. **No pre-existing third-party jars are needed**: `build.gradle` resolves any optional integration API jar missing from `libs/` from Modrinth Maven (`https://api.modrinth.com/maven`, `maven.modrinth` group only, pinned to exact Modrinth version IDs and artifact `@jar` type).

### Git Bash / Linux / macOS

```bash
# 1. Core
./gradlew build

# 2. Copy the plain core jar (NOT -sources.jar) into both addons
cp build/libs/mekanism-1.1.1.jar mekanism_generators/libs/mekanism-1.1.1.jar
cp build/libs/mekanism-1.1.1.jar mekanism_tools/libs/mekanism-1.1.1.jar

# 3. Addons
(cd mekanism_generators && ./gradlew build)
(cd mekanism_tools && ./gradlew build)
```

Outputs (plain jars; `-sources.jar` is for reference only):
- `build/libs/mekanism-1.1.1.jar`
- `mekanism_generators/build/libs/mekanismgenerators-1.1.1.jar`
- `mekanism_tools/build/libs/mekanismtools-1.1.1.jar`

### Windows CMD (from repository root)

```bat
gradlew.bat build
if not exist mekanism_generators\libs mkdir mekanism_generators\libs
if not exist mekanism_tools\libs mkdir mekanism_tools\libs
copy /Y build\libs\mekanism-1.1.1.jar mekanism_generators\libs\mekanism-1.1.1.jar
copy /Y build\libs\mekanism-1.1.1.jar mekanism_tools\libs\mekanism-1.1.1.jar
cd mekanism_generators && gradlew.bat build && cd ..
cd mekanism_tools && gradlew.bat build && cd ..
```

### Windows PowerShell (from repository root)

Use `./gradlew.bat` explicitly in PowerShell so it does not pick the extensionless `gradlew` shell script:

```powershell
.\gradlew.bat build
Copy-Item build\libs\mekanism-1.1.1.jar mekanism_generators\libs\mekanism-1.1.1.jar
Copy-Item build\libs\mekanism-1.1.1.jar mekanism_tools\libs\mekanism-1.1.1.jar
Push-Location mekanism_generators; .\gradlew.bat build; Pop-Location
Push-Location mekanism_tools; .\gradlew.bat build; Pop-Location
```

## Offline builds, hash-verified local libs, and slow networks

`tools/fetch-libs.py` (Python 3 standard library only) downloads the exact 9 pinned `compileOnly` jars from the official Modrinth CDN and verifies their **size and SHA-256** (atomically replacing only verified downloads):

```bash
python tools/fetch-libs.py            # fetch missing or hash-mismatched jars into libs/
python tools/fetch-libs.py --check    # offline verification of libs/ (no network)
```

Once `libs/` has these jars, Gradle uses them directly and contacts **no** Modrinth repository:

```bash
./gradlew build --offline
```

- **Proxy**: `fetch-libs.py` (Python `urllib`) automatically respects `HTTPS_PROXY` / `https_proxy`. For Gradle's own downloads, pass JVM proxy flags or put `systemProp.https.proxyHost` / `systemProp.https.proxyPort` in your user `gradle.properties` (never commit personal proxy ports to this repo).
- **Slow HTTP**: append `-Dorg.gradle.internal.http.connectionTimeout=60000 -Dorg.gradle.internal.http.socketTimeout=60000` to Gradle invocations.
- **Testing Modrinth Maven fallback explicitly**: pass `-PforceRemoteIntegrations` to ignore local `libs/*.jar` and resolve all 9 integration coordinates from Modrinth Maven. All three modules' `compileJava` have been verified with this flag.
- **Local `libs/` scope**: `libs/` is intended for the pinned set installed by `tools/fetch-libs.py`. Avoid dropping other versions of the same integration jar into `libs/` (if an expected filename is missing while an older differently-named jar sits in `libs/`, both could end up on the compile classpath). `--check` also prints a `[WARN]` for any jar in `libs/` that is not in the pinned list, and never creates directories or writes files.
- **Reproducible jars**: all three modules configure `AbstractArchiveTask` with `preserveFileTimestamps = false` and `reproducibleFileOrder = true`, so identical sources produce byte-identical jars.

## GitHub Actions CI

`.github/workflows/build.yml` runs on every push and pull request on `ubuntu-24.04` with Microsoft JDK 25:

1. Validates the Gradle wrapper and checks out the repo.
2. Runs `python3 tools/validate_project.py` to validate module versions, metadata, JSON resources, language keys, workflows, and repository hygiene.
3. Runs `python3 tools/fetch-libs.py` and `python3 tools/fetch-libs.py --check` to populate and verify root `libs/` with SHA-256-verified `compileOnly` jars.
4. Reads the version from `gradle.properties`, builds core, copies `mekanism-${VERSION}.jar` into both addons' `libs/`, and builds both addons.
5. Generates `SHA256SUMS.txt`, validates all three plain mod jars and their checksums, then uploads the versioned `mekanism-fabric-26.3-${VERSION}` workflow artifact (excluding `-sources.jar`).

## GitHub Releases

`.github/workflows/release.yml` runs only for pushed `v*` tags. It verifies that the tag exactly matches `gradle.properties` (for example `v1.1.1`), repeats the clean three-module build and artifact validation, then publishes:

- `mekanism-${VERSION}.jar`
- `mekanismgenerators-${VERSION}.jar`
- `mekanismtools-${VERSION}.jar`
- `SHA256SUMS.txt`

The workflow uses `CHANGELOG.md` as the release body. Published assets therefore always come from the tagged commit rather than from a local workstation build.

## Source regeneration notes (`tools/port.py`)

- `ported/java/**` is generated. Prefer `tools/rewrites.json` or `tools/overrides/java/**` over hand-editing `ported/java`.
- `tools/port.py` writes LF line endings on every OS (`newline="\n"`), defaults `--out` to `ported/java`, and writes `clean-files.txt` next to the report (default `build/clean-files.txt`, gitignored).
- Patches accept an optional `"count"` field (`tools/rewrites.json` `patches[].count`) to assert the exact number of literal occurrences. Pass `--strict` to make any missed patch or `count` mismatch exit non-zero instead of printing a warning.
- **Do not blindly regenerate `ported/java` over the committed tree from a moving `26.3` branch HEAD.** The committed `ported/java` corresponds to a specific upstream snapshot plus later targeted fixes (integrations, mixins, performance, `tools/overrides`); regenerating from a newer upstream branch tip produces dozens of content drift files. Always diff into a scratch `--out` directory first and review before replacing committed sources.
- `tools/sync-*.sh` scripts work on both Git Bash (uses `cygpath` only when available) and Linux/macOS, and pick `python3` or `python` automatically.
