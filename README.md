# JQuanta Common

**What all subjects of [Learn and play with science, in Java](https://jquanta.dev/) share.** [The architecture](https://jquanta.dev/docs/architecture.html) shows where it fits, and [the Javadoc](https://jquanta.dev/javadoc/common/) describes every class and method.

## Examples

For everything that you can show or play, there is a small program that you can run. They are in the package `jquanta.common.examples`, in the folder [src/test/java](src/test/java/jquanta/common/examples). They are not in the library itself, so download this repository to run them, from your editor or with:

```
./mvnw test-compile exec:java -Dexec.classpathScope=test \
    -Dexec.mainClass=jquanta.common.examples.CesiumClockExample
```

| Example | Uses | What you see |
|---|---|---|
| `TeaChartExample` | `SimpleChart` | When can you drink your tea? |
| `MoonLandingExample` | `SimpleAnimation` | A landing on the Moon |
| `SolarSystemExample` | `PlanetaryAnimation` | The planets from Mercury to Jupiter |
| `SatelliteExample` | `Animation3D` | A space station around the Earth |
| `SnowflakeExample` | `AtomAnimation` | Why does a snowflake have six sides? |
| `ElectronExample` | `LevelAnimation` | The electron of hydrogen jumps, and gives light |
| `CesiumAtomExample` | `LevelAnimation` | An atom of cesium catches a microwave |
| `CesiumClockExample` | `GridAnimation` | Turn the dial of an atomic clock, until nearly all atoms change |
| `GridExample` | `GridAnimation` | Measles in a town |
| `TriangleExample` | `SimpleDrawing` | Chance draws triangles in triangles |
| `WaveExample` | `WaveAnimation` | A guitar string |
| `ParticleExample` | `ParticleAnimation` | A and B meet, and become AB |
| `HistogramExample` | `HistogramAnimation` | The sum of two dice |
| `VectorFieldExample` | `VectorFieldAnimation` | A population that grows until its world is full |
| `MapExample` | `SimpleMap` | The Afsluitdijk |
| `MapGridExample` | `SimpleMap`, `GeoGrid` | How far is it to the Afsluitdijk? |
| `MapAnimationExample` | `MapAnimation` | The waves of an earthquake near Japan |
| `WorldMapExample` | `WorldMap` | Two ways to fly from Amsterdam to Vancouver |
| `SoundExample` | `SimpleSound` | Four chords, on three instruments |
| `SheetMusicExample` | `SheetMusic` | The start of the Ode to Joy |

## Charts and drawings

Every class works in three steps: create it, add points, show it. Add everything before `show()`: after it, only `SimpleChart` still changes.

| Class | What it shows |
|---|---|
| `SimpleChart` | A chart with lines and dots, that knows the units of its axes. It is live: points added after `show()` appear in the open window, so you can watch a line grow. Its axes also show temperatures, such as 20 °C, and other values that count from a fixed zero |
| `SimpleAnimation` | Things that move up, down and sideways |
| `PlanetaryAnimation` | Stars, planets, moons and satellites |
| `Animation3D` | Things that move in three directions |
| `AtomAnimation` | A flight through a molecule or a crystal, or the cloud of an electron |
| `LevelAnimation` | An electron that jumps between the levels of an atom, and the light that comes out |
| `SimpleDrawing` | Shapes, without axes |
| `GridAnimation` | A grid of cells that changes step by step with your rule, such as the Game of Life or measles in a town |
| `WaveAnimation` | Waves along a line, their sum, and the places that never move |
| `ParticleAnimation` | Particles that bounce in a box, off walls and off each other, and can react |
| `HistogramAnimation` | A bar chart that fills up, value by value, such as the sums of two dice |
| `VectorFieldAnimation` | A field of arrows, with particles that follow them |

The six new animations can have 2 sliders below them, which change your program while it plays.

**Look closer:** in a `SimpleChart` and a `PlanetaryAnimation`, the wheel of your mouse zooms toward the mouse, and you drag the picture to move it. Call `noZoom()` before `show()` to always see everything. A `SimpleAnimation` and a `SimpleDrawing` always show everything, unless you call `allowZoom()` before `show()`. When you can zoom, the keys + and -, the arrows and 0 work too, like on a map, and so do the buttons below the picture. In a chart, you can also drag a box around a part, and you move it by dragging with Ctrl (Alt on a Mac). `Animation3D` always zooms, and has these keys and buttons too. `SolarSystemExample`, `MoonLandingExample` and `TeaChartExample` show it. With `setPicture()`, a ball in a `SimpleAnimation` can look like a rocket, a car or a lander, as in `MoonLandingExample`. With `showStars()`, a `PlanetaryAnimation` or a `SimpleAnimation` has a sky full of stars behind it. With `showSky()`, a `SimpleAnimation` has a sky that gets darker higher up, until you see the stars.

They are in the package `jquanta.common.charts`.

## Maps

`SimpleMap` works in the same way: create it, add your lines, zones and places, show it.

```java
GeoCorridor dike = GeoCorridor.fromResource("/routes/afsluitdijk.csv");

SimpleMap map = new SimpleMap("The Afsluitdijk");
map.addCorridor("The dike", dike);
map.addBuffer("Less than 2 km from the dike", dike, new Length(2, Length.Unit.km));
map.addPlace("North Holland", dike.places().getFirst());
map.addPlace("Friesland", dike.places().getLast());
map.addInfo("Length", Rounded.text(dike.length(), Length.Unit.km));
map.show();
```

| Class | What it does |
|---|---|
| `SimpleMap` | A window with a map, your lines, zones, areas and places, and a panel with information if you want one |
| `WorldMap` | A window with the whole Earth, and a button for each way to make it flat. `WorldMapExample` shows it. The land is not in this library: you add it with `setLand` |
| `GeoCorridor` | A route on the Earth: how long is it, and how far away is a place? |
| `GeoPlace` | One place on the Earth, with its latitude and longitude |
| `MapAnimation` | Things that move on a map: a ship, a plane, or the waves of an earthquake. `MapAnimationExample` shows it |
| `GreatCircle` | The shortest way over the round Earth: its length, its compass course, and the places on the way |
| `RhumbLine` | The way that keeps one compass course. On a map of Mercator it is a straight line |
| `GeoPolygon` | An area on the Earth, with holes and islands: how large is it, and is a place in it? |
| `GeoGrid` | A number for every square, such as the height or how many people live there. `SimpleMap` gives each square a color. `MapGridExample` shows it |
| `ColorScale` | From a number to a color. A higher number is always darker, so it also works in gray |
| `GeoBounds` | The smallest box around places |
| `MapProjection` | Four ways to make the round Earth flat, and how much each one stretches |
| `Coordinates` | Writes and reads 52° 5' 26.5" N, 5° 7' 17.0" E |
| `DutchGrid` | A place in the grid of the Netherlands, in meters |

They are in the package `jquanta.common.maps`, since version 0.2.0. `WorldMap`, and everything from `GreatCircle` to the end of the table, is new in version 0.6.0. `MapExample` is the program above.

**Look around:** drag the map. Zoom with the wheel of your mouse, a double click, or + and -. The arrows work too. Press 0 to see everything again.

**Which map?** You see OpenStreetMap, and you need nothing for it. Do you prefer Mapbox Outdoors? Then you need your own token, which is a kind of password. You get one with a free Mapbox account, at https://console.mapbox.com/account/access-tokens/. Put it in a file `.env`, as `MAPBOX_ACCESS_TOKEN=pk...`. In this repository, you can copy `.env.example` to `.env`. `SimpleMap` looks for it in this order:

1. The environment variable `MAPBOX_ACCESS_TOKEN`
2. The file `.env` in the folder where your program runs
3. The file `.env` in a folder above it. So one file can serve all your projects

It never looks in the folders inside it. An editor often runs your program in the folder that you opened, so that is the best place for `.env`.

Keep your token out of git, and don't put it in `src/main/resources`: everything in there becomes a part of your program, and everybody who gets your program can read it.

## Sound

`SimpleSound` plays notes: create it, add notes, play it.

```java
SimpleSound sound = new SimpleSound(Instrument.PIANO, 100);
sound.add(4, 60, 64, 67);      // a chord of 3 notes, 4 beats long
sound.add(1, 72);              // then one note, 1 beat long
sound.play();
```

Every note is a number, like the keys of a piano from left to right: 60 is the C in the middle. You choose a piano, a guitar or strings. Java makes the sound itself, so you need no files and no internet. How real it sounds depends on your computer: Java uses the instruments of your Mac or of Windows, and on Linux those of a file that you can install, such as `/usr/share/soundfonts/default.sf2`. Without them, the instruments are much simpler.

`play()` waits until the music is done. `start()` doesn't, and then `beat()` tells where the music is, so an animation can move with it. With `-Djquanta.sound=off`, everything is silent and `play()` doesn't wait: good for tests.

`setLoudness(Loudness.VERY_SOFT)` makes all notes that you add after it very soft. There are six steps, from `VERY_SOFT` to `VERY_LOUD`. For smaller steps, give a number from 1 to 127.

`SoundExample` plays four chords.

### Sheet music

`SheetMusic` writes notes on paper, the way musicians read them, and plays them. The notes that you hear are red.

```java
SheetMusic music = new SheetMusic("Two hands", 100);
music.setKey("D");
SheetMusic.Staff right = music.addStaff(Clef.TREBLE);
SheetMusic.Staff left = music.addStaff(Clef.BASS);
right.add(1, "F#4");              // one note, 1 beat long
right.add(1, "G4");
right.add(2, "A4");
left.add(4, "D3", "A3");          // two notes together, 4 beats long
music.addText(0, "D");            // the name of the chord
music.show();
```

You write a note as its letter and its octave: "C4" is the C in the middle of the piano. Numbers work too, just like in `SimpleSound`. Bar lines, beams, rests, ties, sharps and flats come by themselves. So does a reminder: after an F sharp, an F in the next bar or in another octave gets a natural. One beat is always a quarter note.

`hold()` puts a hold sign, a fermata, above the notes or the rest that you added last. They last twice as long, and all staves wait for them. For a viola, there is `Clef.ALTO`. Do you show only a part of a piece? Then `noEndLine()` leaves out the thick line at the end.

Loud and soft are easy too. The letters and the long signs that open or close come below the staff, and you hear the difference:

```java
right.setLoudness(Loudness.SOFT);          // from the next note on
right.changeLoudness(4, Loudness.LOUD);    // louder and louder, during the next 4 beats
```

Do you have an animation that plays the same music already? Then `music.panel(...)` gives you the paper without sound, to put in a window of your own. You tell it the beat of now, for example with the `beat()` of a `SimpleSound`, and the red notes follow.

Do you draw a picture about keys? `SheetMusic.drawKey(...)` draws a short staff in it, with the sharps or flats of one key.

It doesn't do everything yet: there are no slurs, no repeats, no changes of key or time halfway, and no more than two voices on one staff. `SheetMusicExample` plays the start of the Ode to Joy.

All of this is in the package `jquanta.common.sound`.

## Numbers

| Class | What it does |
|---|---|
| `Probability` | A chance between 0 and 1. Nothing else is possible |
| `Fraction` | An exact number: 1/10 + 2/10 is exactly 3/10 |
| `Rounded` | Shows a quantity with three digits, such as 9.84 m, 0.300 m or 1.99 · 10³⁰ kg. Temperatures too: 20.0 °C or 293 K. Need more digits? Then you choose how many |

They are in the package `jquanta.common`. `Probability` and `Fraction` are there since version 0.2.0.

## Use it

To use them in your own program, add this to the `pom.xml` of your project:

```xml
<dependency>
    <groupId>dev.jquanta</groupId>
    <artifactId>jquanta-common</artifactId>
    <version>0.7.0</version>
</dependency>
```

As long as the version begins with 0, a next version can still change how you use these classes.

- **Used by:** JQuanta Physics, JQuanta Chemistry, JQuanta Biology and JQuanta Maths. A change here is a change for all of them, so test them all.
- **To try a change in a subject:** `./mvnw install` puts this library on your own computer, where the subjects find it.
- **You need:** Java 25 or newer. `./mvnw` gets Maven for you, and on Windows you type `.\mvnw`. The library uses DJUnits, JFreeChart and JXMapViewer2.
- **The map of the Earth** is the [Blue Marble](https://commons.wikimedia.org/wiki/File:Whole_world_-_land_and_oceans.jpg) of NASA Earth Observatory, made smaller. It is in the public domain.

- **The maps** are © [Mapbox](https://www.mapbox.com/about/maps/) and © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright). These names have to stay on the map. The Mapbox logo belongs to Mapbox.
- **[JXMapViewer2](https://github.com/msteiger/jxmapviewer2)** moves and zooms the map. It has its own license, the LGPL. We use it as it is, as a separate library.
- **The signs of the sheet music** come from the font [Bravura](https://github.com/steinbergmedia/bravura) of Steinberg. It has its own license, the [SIL Open Font License](src/main/resources/jquanta/common/sound/Bravura-license.txt). We use it as it is.

Free to use, change and share under the [BSD 3-Clause license](LICENSE).
