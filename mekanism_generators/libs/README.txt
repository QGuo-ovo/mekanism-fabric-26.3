Put the Mekanism (Fabric Port) jar here, built from the base project:

    cd Mekanism_Core_26.3
    ./gradlew build
    copy build/libs/mekanism-1.0.0.jar  ->  <this folder>/mekanism-1.0.0.jar

Only the plain jar (not mekanism-1.0.0-sources.jar). The name is configured by mekanism_jar in gradle.properties.
The jar needs the 'mekanism_addon' entrypoint hook (docs/BASE-CHANGES.md), otherwise the game refuses to start with an explanatory error.
