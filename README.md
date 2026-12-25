# RoadWeaver (26.2 server-only port)

Unofficial, server-only port of [RoadWeaver](https://github.com/shiroha-233/RoadWeaver) 2.3.1 to
Minecraft 26.2 for private testing. All credit for the mod goes to its upstream author.
MIT licensed, see LICENSE and NOTICE. If upstream ships a 26.x build, use that instead.

# RoadWeaver 26.2 port scaffold

Fabric-only, single module. Sources = upstream branch `1.21.1-Architectury` (2.3.1, commit 118e767,
MIT) with `common/` + `fabric/` merged into src/main. Loom 1.18 + Gradle 9.7.1, needs a Java 25 JDK.

    export JAVA_HOME=<jdk25>; ./gradlew --no-daemon compileJava
libs/ holds Modrinth jars (not saved): cloth-config 26.2.155, architectury-api 21.1.12, modmenu 20.0.3.
Fetch them with ../fetch.py <project> 26.2 <version> libs.

Status 2026-10-09: does not compile. 1,010 errors in 140 of 382 files (first pass, real count is higher).

## Update
Server-only port compiles and boots on 26.2. See ../FINDINGS.md. Helpers: tools/fix.py (error-driven
renames), tools/boot.sh (rebuild + boot a 26.2 server, needs rig/run26.py and jars26 in the job tmp dir,
paths are hardcoded in boot.sh and need editing on another machine).

## Atlas roads (worlds made with the elysium_atlas mod)

Old roads between the atlas's ruined cities and warp stations, on top of the structure roads. There is no town layer yet.
Off by default. Turn on in `config/roadweaver/roadweaver.json`:

```json
{"planning": {"atlasRoads": true, "roadWear": 0.25}}
```

- `atlasRoads`: neighbouring places are always linked, some looser pairs depend on the world seed, and each road
  wanders on seeded noise, then settles for the flattest dry ground near that line (`planning/AtlasNetwork.java`).
- Routes: each leg is searched on an 8-block grid that charges for slope, so roads go round hills rather than
  straight up them (`planning/AtlasRoute.java`).
- Water: routes avoid it where they can. Where a road does cross an atlas river or lake
  (`features/path/pathlogic/core/OldCrossing.java`), up to 10 blocks wide becomes a ford or a low span, and wider
  becomes a ruined bridge on piers with seeded gaps. Over 100 blocks only the stubs at each bank stand.
- A road into a city runs on until it reaches the city's first streets or lots.
- `roadWear` (0 to 0.9): share of the road surface lost to time, in seeded stretches and ragged patches.

Two more `planning` settings shape the atlas roads:

```json
{"atlasStops": [[-679095, -297536]], "atlasKeepClear": [[-678865, -297710, 150]]}
```

`atlasStops` adds points [x, z] the network runs through, such as one near spawn. `atlasKeepClear` lists circles
[x, z, radius] the roads go round. Both are empty by default.

## How roads sit on the land

`planning.roadBlend` (default true) applies to every road the mod makes. Nothing is cut or filled: the track is
laid into the ground that is there, using blocks that match it (soil, sand, red rock, stone, snow), with a ragged
edge of varying width, stretches that nearly vanish and a little regrowth
(`features/path/pathlogic/core/BlendedPaver.java`). Set it to false for graded, paved roads.

The mod places no light sources. Lamp posts are replaced by the odd bare or fallen post, and lights inside the
bundled roadside buildings are removed or left unlit.

To back out, set `atlasRoads` to false. Roads already planned or built in a world stay.
