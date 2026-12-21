# JQuanta Common

**What all subjects of [Learn and play with science, in Java](https://markhm.github.io/) share.** Every class works in three steps: create it, add points, show it.

| Class | What it shows |
|---|---|
| `SimpleChart` | A chart with lines and dots, that knows the units of its axes |
| `SimpleAnimation` | Things that move up, down and sideways |
| `PlanetaryAnimation` | Stars, planets, moons and satellites |
| `Animation3D` | Things that move in three directions |
| `SimpleDrawing` | Shapes, without axes |

They are in the package `jquanta.common.charts`. `jquanta.common.Rounded` shows a quantity with three digits.

- **Used by:** Stevin Physics, Van 't Hoff Chemistry, Van Leeuwenhoek Biology and Huygens Maths. A change here is a change for all of them, so test them all.
- **To try a change in a subject:** `mvn install` puts this library on your own computer, where the subjects find it.
- **You need:** Java 25 or newer, and Maven. It uses DJUnits and JFreeChart.
- **The map of the Earth** is the [Blue Marble](https://commons.wikimedia.org/wiki/File:Whole_world_-_land_and_oceans.jpg) of NASA Earth Observatory, made smaller. It is in the public domain.

Free to use, change and share under the [BSD 3-Clause license](LICENSE).
