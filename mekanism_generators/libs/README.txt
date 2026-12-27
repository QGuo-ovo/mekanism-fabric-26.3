Put the Mekanism (Fabric Port) core jar here, built from the repository root (this folder is mekanism_generators/libs).

Run from the repository root (Git Bash / Linux / macOS):
    ./gradlew build
    cp build/libs/mekanism-1.1.0.jar mekanism_generators/libs/mekanism-1.1.0.jar

Or from Windows CMD (in the repository root):
    gradlew.bat build
    copy /Y build\libs\mekanism-1.1.0.jar mekanism_generators\libs\mekanism-1.1.0.jar

Only the plain jar (not mekanism-1.1.0-sources.jar). The name is configured by mekanism_jar in gradle.properties.
The jar needs the 'mekanism_addon' entrypoint hook (../docs/BASE-CHANGES.md), otherwise the game refuses to start with an explanatory error.
