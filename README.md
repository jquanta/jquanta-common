# JQuanta Common

**What all subjects of [Learn and play with science, in Java](https://jquanta.dev/) share.** [The architecture](https://jquanta.dev/docs/architecture.html) shows where it fits.

## Charts and drawings

Every class works in three steps: create it, add points, show it.

| Class | What it shows |
|---|---|
| `SimpleChart` | A chart with lines and dots, that knows the units of its axes |
| `SimpleAnimation` | Things that move up, down and sideways |
| `PlanetaryAnimation` | Stars, planets, moons and satellites |
| `Animation3D` | Things that move in three directions |
| `SimpleDrawing` | Shapes, without axes |

They are in the package `jquanta.common.charts`.

## Numbers

| Class | What it does |
|---|---|
| `Probability` | A chance between 0 and 1. Nothing else is possible |
| `Fraction` | An exact number: 1/10 + 2/10 is exactly 3/10 |
| `Rounded` | Shows a quantity with three digits, such as 9.84 m |

They are in the package `jquanta.common`. `Probability` and `Fraction` are new: they come with the next version, 0.2.0.

## Use it

To use them in your own program, add this to the `pom.xml` of your project:

```xml
<dependency>
    <groupId>dev.jquanta</groupId>
    <artifactId>jquanta-common</artifactId>
    <version>0.1.0</version>
</dependency>
```

As long as the version begins with 0, a next version can still change how you use these classes.

- **Used by:** JQuanta Physics, JQuanta Chemistry, JQuanta Biology and JQuanta Maths. A change here is a change for all of them, so test them all.
- **To try a change in a subject:** `mvn install` puts this library on your own computer, where the subjects find it.
- **You need:** Java 25 or newer, and Maven. It uses DJUnits and JFreeChart.
- **The map of the Earth** is the [Blue Marble](https://commons.wikimedia.org/wiki/File:Whole_world_-_land_and_oceans.jpg) of NASA Earth Observatory, made smaller. It is in the public domain.

Free to use, change and share under the [BSD 3-Clause license](LICENSE).
