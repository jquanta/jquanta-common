# What changed

Every version of JQuanta Common, newest first. The version on top, with "Not released yet", is the one that is being made: add a line there for every change that you notice when you use it. Start a version with one sentence that sums it up: the page Development shows it on the line of that version.

## 0.8.0

Not released yet.

Examples that are easy to find, and an atomic clock.

### Added

- All examples are together in the package `jquanta.common.examples`, and the README has a table of them. They are still between the tests, so not in the library itself.
- `CesiumAtomExample` and `CesiumClockExample`: how an atomic clock works. An atom of cesium catches a microwave, and you turn the dial until nearly all atoms do.
- `SatelliteExample` and `TriangleExample`: the first examples of `Animation3D` and `SimpleDrawing`.

### Changed

- `LevelAnimation` can show levels that are very close together, with their energies in µeV. It knows microwaves and radio waves, and if all jumps go up, it leaves out the spectrum, because no light comes out.

## 0.7.0 (29 December 2026)

Atoms: fly through a crystal, see the cloud of an electron, and watch it jump between its levels.

### Added

- `AtomAnimation`: atoms in space. You start between the atoms and fly out, until you see the whole molecule or crystal. It shows sticks between atoms that hold each other, and the cloud of an electron.
- `LevelAnimation`: an electron that jumps between the levels of an atom. You see the photon that comes out or goes in, in its real color, and the lines in the spectrum.
- `Crystal`: how the atoms of salt, diamond and ice are stacked, with their real distances.
- `Hydrogen`: the energies of its electron, the light of every jump, and the places where you could find the electron.

## 0.6.1 (26 December 2026)

The maps also work in a small window.

### Fixed

- In a narrow window, a `WorldMap` lost a button and a part of the legend. Now they continue on the next line, and the map gets the space that is left.
- The sliders of a `SimpleMap` and a `MapAnimation` also continue on the next line, if they don't fit next to each other.

## 0.6.0 (26 December 2026)

Maps that measure: distances, courses and areas on the round Earth, a world map that you can make flat in different ways, and a color for every square. And music gets loud and soft.

### Added

- `SheetMusic.panel(...)`: the music on paper without sound, for a window of your own. It follows the beat of something else that plays, such as an animation.
- `SheetMusic.drawKey(...)`: the sharps or flats of a key on a short staff, in a picture of your own.
- Loud and soft: `setLoudness(...)` in `SimpleSound` and `SheetMusic`, with six steps from `Loudness.VERY_SOFT` to `Loudness.VERY_LOUD`. In `SheetMusic`, `changeLoudness(...)` lets the music get louder or softer little by little. You see it below the staff, the way musicians write it, and you hear it.
- `GreatCircle` and `RhumbLine`: the shortest way over the round Earth, and the way that keeps one compass course. How long is it, in which direction do you leave, and where are you halfway? `corridor()` makes a route of it for on the map. `GeoPlace.destination(...)` tells where you arrive with a course and a distance.
- `GeoPolygon`: an area on the Earth, such as a country with islands and lakes. How large is it, and is a place in it? It also works around a pole and across the line of 180 degrees. `GeoBounds` is the smallest box around places.
- `MapProjection`: five ways to make the round Earth flat, and how much each one stretches: Mercator, equal area, equirectangular, and two round maps: one with the right distances from one place, and one with the right areas around it.
- `Coordinates`: writes and reads a place with degrees, minutes and seconds. `DutchGrid`: the grid of the Netherlands, in meters, that Dutch open data uses.
- `WorldMap`: the whole Earth, with a button for each `MapProjection`. Your routes, areas and places change with it. `addCircles(...)` puts equally large circles all over the Earth, so you see how a map stretches them. The land is not in this library: you give it with `setLand(...)`. It can also show one country, with `setView(...)`, and color every town or county of it.
- `SimpleMap.addArea(...)`: an area on the map, also with holes and islands.
- `SimpleMap.addGrid(...)`, `GeoGrid` and `ColorScale`: a color on the map for every square, such as the height or how many people live there. The squares can follow latitude and longitude, or the grid of the Netherlands.
- `SimpleMap.addSlider(...)`: changes a grid and an information text while you look at the map, such as what is under water when the sea gets higher.
- `SimpleMap.addSource(...)`: thanks the makers of your data on the map, with a link.
- `WorldMapExample` and `MapGridExample`, between the tests.

## 0.5.0 (25 December 2026)

Sheet music: write notes, see them on paper the way musicians read them, and hear them.

### Added

- `SheetMusic`, in the package `jquanta.common.sound`: give it notes such as "C4" or "F#4", and it writes them on paper and plays them. The notes that you hear are red. Bar lines, beams, stems, rests, ties, triplets, sharps and flats come by themselves, and the music continues on a new line when a line is full. After an F sharp, an F in the next bar or in another octave gets a natural as a reminder. The tempo is above the music. It can have more than one staff, for example for two hands on a piano or for a few violins, and two voices on one staff. There is a treble clef, a bass clef, and an alto clef for the viola. You choose the key, the time (such as 3/4), words above the music (such as the names of chords) and a color for a part of the notes. `hold()` puts a hold sign (a fermata) above a note or a rest: it lasts twice as long, and everybody waits. `noEndLine()` is for a part of a piece, when the music goes on after it. In the window, you can play it again, choose another instrument, and make it larger or smaller.
- `SheetMusicExample`, between the tests: the start of the Ode to Joy.

## 0.4.0 (24 December 2026)

Six new animations: grids, waves, particles, histograms, vector fields and moving things on a map, zoom where you want it, and sound.

### Added

- `GridAnimation`: a grid of cells that changes step by step with a rule, such as the Game of Life or measles in a town. Each number can have its own color and name, and the legend counts the cells. Without colors, it is a heat map.
- `WaveAnimation`: waves along a line, such as a string or a rope. It can show their sum, and the places that never move: the nodes of a standing wave.
- `ParticleAnimation`: particles that fly through a box and bounce off the sides, off walls and off each other, with all their energy and momentum. Two particles that bump into each other can react, such as A and B that become AB.
- `HistogramAnimation`: a bar chart that fills up, value by value, from your values or from an experiment such as two dice. It can show the chances that you calculated, so you can compare.
- `VectorFieldAnimation`: a field of arrows, such as a slope field, with particles that follow the arrows. The arrows can also be an acceleration, like gravity.
- `MapAnimation`: things that move on a map, from points at times, from a formula, or as a ring that grows, such as the waves of an earthquake. It works like `SimpleMap`.
- `Slider`: every new animation can have 2 sliders below it, that change your program while it plays.
- An example program for each new animation, between the tests, such as `GridExample` and `MapAnimationExample`.
- Zoom in `SimpleChart`, `PlanetaryAnimation`, `SimpleAnimation` and `SimpleDrawing`: zoom with the wheel of your mouse toward the mouse, and drag to move. The keys + and -, the arrows and 0 work too, and so do the buttons +, - and Reset below the picture. Charts and planets zoom by default, and `noZoom()` turns it off. A `SimpleAnimation` or a `SimpleDrawing` zooms only after `allowZoom()`, so it stays simple for a beginner. In a `PlanetaryAnimation`, your zoom comes on top of what the animation chooses to show, and the scale still tells the real distance.
- `Animation3D`, which always zooms, has the same keys and buttons now.
- `PlanetaryAnimation.showStars()`: a sky full of stars behind the bodies, faint and bright, white, blue, yellow and red, with the band of the Milky Way. The stars stand still when you zoom or move. Without it, the sky has a few faint stars, as before. `SolarSystemExample` uses it.
- `SimpleAnimation.showStars()`: the same sky full of stars behind the balls, with grey ground below them, as on the Moon. The text and the lines are light then, and the balls a little lighter. Without it, the background is white, as before. `MoonLandingExample` uses it.
- `SimpleAnimation.setPicture()`: a ball can look like a rocket, a car or a lander. The picture has its real width, so it grows when you zoom in, but you can always see it: its longest side is never shorter than 64 pixels. It can change at a time, for example when an engine stops.
  A picture can reach below its ball too, for example a flame below a rocket.
- `SimpleAnimation.showSky()`: a sky that is light blue near the ground and turns dark blue, and then black with stars, higher up, as you see it from a rocket. The color belongs to the height, so it moves along when you zoom or move. Below zero is the ground.
- Long distances in a `SimpleAnimation` show in kilometers, such as "20 km", once the lines are a kilometer or more apart.
- `SolarSystemExample`, `MoonLandingExample` and `TeaChartExample`, between the tests: three examples where zooming in shows more, such as the inner planets next to Jupiter. In `MoonLandingExample`, a lander drawn in Java comes down, with a flame that shows how hard its engine pushes.
- `SimpleSound`, in the new package `jquanta.common.sound`: play a chord, a melody or a whole piece of music on a piano, a guitar or strings. Java makes the sound itself, so you need no files and no internet. An animation can ask for the beat of now, and so move together with the music. `SoundExample`, between the tests, plays four chords on each instrument.

### Changed

- In a `SimpleAnimation`, a flight that is higher than it is wide is in the middle of the window now, and no longer at the left. A ball that stands still has no marks.
- A `SimpleChart` window has the buttons +, - and Reset below the chart now, and zooms with the wheel of your mouse and the keys too. Dragging a box over it still zooms in. With `noZoom()`, you always see the whole chart.

## 0.3.1 (24 December 2026)

A map across the date line now starts where everything fits.

### Fixed

- `SimpleMap`: a map with places or routes on both sides of the line between 180 and -180 degrees, such as Vancouver and Tokyo, started with the whole world, and Tokyo was not visible. Now it starts where everything fits, over the Pacific Ocean.

## 0.3.0 (22 December 2026)

A complete Javadoc, temperatures in the charts, and many fixes.

### Added

- A description of every package in the Javadoc.
- A footer with the license on every page of the Javadoc.
- A comment on every public part, with real paragraphs, examples and formulas such as 1/2 · 2/3 = 1/3. The comments are written in Markdown now.
- Links from the Javadoc to the DJUnits types, so you see `Mass` instead of `org.djunits.quantity.Mass`.
- `SimpleChart` and `Rounded` show temperatures, such as 20 °C or 68.0 °F, and other values that count from a fixed zero, such as a time on the clock. The unit chooses the zero: 20 °C is 293 K.
- `SimpleMap.addPlace`: a dot with a name, such as the start of a route.
- `Rounded.text(quantity, unit, digits)`, for when three digits hide what matters: 1.0000000004 s is 1.00 s with three digits.

### Changed

- `Rounded` always shows three digits: 9.80 m and 0.300 m, no longer 9.8 m and 0.3 m. Very large and very small numbers get a power of ten, such as 1.99 · 10³⁰ kg and 6.67 · 10⁻¹¹ m.
- `SimpleAnimation`, `PlanetaryAnimation`, `Animation3D`, `SimpleDrawing` and `SimpleMap` don't change anymore after `show()`. A change after it was quietly lost, and is now an `IllegalStateException` that tells you to add everything before `show()`. `SimpleChart` stays live.
- The classes with a window, such as `SimpleChart` and `SimpleMap`, are `final` now.

### Fixed

- `SimpleChart`: a chart that was shown before its first point had no names on its axes. Now the first point brings them.
- `SimpleChart`: the open chart drew itself again 4 times for every update of a line. Now only when the color or the dot of a line really changes.
- `Probability.toString()` wrote 33,3% on a computer in Dutch or German, and 33.3% in English. Now it always writes 33.3%.
- `SimpleAnimation` hung when balls that go sideways never left 0 m.
- `SimpleChart`, `SimpleAnimation`, `PlanetaryAnimation` and `Animation3D` refuse a point at infinity or NaN, and ask if there is a division by 0.
- `SimpleChart`: a chart that was shown twice only kept the last window up to date. Now both windows are live, until you close them.
- `Rounded` gave a `NumberFormatException` for NaN and infinity. Now it writes NaN, ∞ and -∞.
- `Fraction`: adding or multiplying fractions with large numbers gave an `ArithmeticException`, even when the answer fits in a `long`. Now that only happens when the answer itself is too large. A fraction with the smallest `long`, such as -9223372036854775808/2, works too.
- `Probability.of(wins, games)` turned -1 wins in -2 games into 50%. Now it tells you that you can't win -1 times in -2 games, and the same for 0 games or more wins than games. -0.0 is 0 now, so it never prints as -0.0%.
- `Probability.atLeastOnce` stays precise for very small chances, such as one in a million.
- `Probability.toString()` wrote 0.0% for a chance that is not 0, and 100.0% for one that is not 1. Now it writes < 0.1% and > 99.9%.
- `GeoCorridor.fromResource` reads a file that Excel saved as CSV UTF-8. The invisible mark at its start was a problem.
- `MapboxToken`: a note behind the token in `.env`, such as `pk.abc # my token`, is no longer a part of the token. A `.env` that Notepad saved with an invisible mark at its start works too.
- The Javadoc said that the program stops when you close a window. It stops when all windows are closed and your main method is done.
- The Javadoc of `SimpleMap` pointed to `.env.example`, which is not in the jar. It now tells what to write in `.env`.
- The maps asked for tiles as JQuanta 0.2. Now they tell their real version.

### Tests

- Tests for nearly all of the code: 99% of the lines, up from 92%. The maps are tested without the internet.
- A test that fails when a public part has no comment, so that the Javadoc stays complete.

## 0.2.0 (22 December 2026)

Fractions, chances and maps of the real world, and charts that stay live.

### Added

- `Fraction` and `Probability`: exact fractions and chances. They came from JQuanta Maths, so every subject can use them.
- `SimpleMap`: maps of the real world, with routes, zones and places. With a Mapbox token, it shows Mapbox Outdoors, and otherwise OpenStreetMap.
- `SimpleChart` is live: points that you add after `show()` appear at once, about 30 times a second.

### Fixed

- `SimpleDrawing.show()` opened an empty window.

### Releases and tests

- A version is published on Maven Central from GitHub, after the maintainer approves it. Every file is signed.
- The tests run on GitHub after every change, also for the windows, and Codecov shows how much of the code they cover.

## 0.1.0 (21 December 2026)

The first version, on Maven Central.

- `Rounded`: a quantity written with three digits.
- The charts, animations and drawings that all subjects share: `SimpleChart`, `SimpleAnimation`, `PlanetaryAnimation`, `Animation3D` and `SimpleDrawing`.
