/// Maps of the real world, with routes and places on top. [SimpleMap] makes one in three steps: create it, add
/// routes, show it. A [GeoPlace] is a place on the Earth. A [GeoCorridor] is a route, such as a road, a
/// river, a dike or a power line, with a zone around it. The map comes from Mapbox when you have a Mapbox token, and
/// else from OpenStreetMap.
///
/// [MapAnimation] shows things that move on the map: a ship along its positions, a boat that follows a formula, or a
/// ring that grows, such as the waves of an earthquake.
///
/// [WorldMap] shows the whole Earth, made flat in different ways. A [GeoGrid] has a number for every square, and a [ColorScale]
/// gives it a color on a [SimpleMap].
///
/// Calculate on the round Earth with a [GreatCircle], the shortest way, a [RhumbLine], the way with one compass course, and a
/// [GeoPolygon], an area. A [MapProjection] makes the round Earth flat. [Coordinates] reads and writes degrees, minutes and
/// seconds, and [DutchGrid] is the grid of the Netherlands.
package jquanta.common.maps;
