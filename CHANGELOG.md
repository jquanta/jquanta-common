# What changed

Every version of JQuanta Common, newest first. The version on top, with "Not released yet", is the one that is being made: add a line there for every change that you notice when you use it.

## 0.3.0

Not released yet.

### Added

- A description of every package in the Javadoc.
- A footer with the license on every page of the Javadoc.
- A comment on every public part, with real paragraphs, examples and formulas such as 1/2 · 2/3 = 1/3. The comments are written in Markdown now.
- Links from the Javadoc to the DJUnits types, so you see `Mass` instead of `org.djunits.quantity.Mass`.

### Fixed

- `SimpleChart`: a chart that was shown before its first point had no names on its axes. Now the first point brings them.
- `SimpleChart`: the open chart drew itself again 4 times for every update of a line. Now only when the color or the dot of a line really changes.
- `Probability.toString()` wrote 33,3% on a computer in Dutch or German, and 33.3% in English. Now it always writes 33.3%.

### Tests

- Tests for nearly all of the code: 99% of the lines, up from 92%. The maps are tested without the internet.
- A test that fails when a public part has no comment, so that the Javadoc stays complete.

## 0.2.0 (22 December 2026)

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
