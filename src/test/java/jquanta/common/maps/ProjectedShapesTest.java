package jquanta.common.maps;

import org.junit.jupiter.api.Test;

import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

public class ProjectedShapesTest {

    private static final GeoPlace AMSTERDAM = new GeoPlace(52.31, 4.76);
    private static final List<MapProjection> PROJECTIONS = List.of(
            new MapProjection.Mercator(), new MapProjection.EqualArea(), new MapProjection.Equirectangular(),
            new MapProjection.AzimuthalEquidistant(AMSTERDAM), new MapProjection.AzimuthalEquidistant(new GeoPlace(90, 0)),
            new MapProjection.AzimuthalEquidistant(new GeoPlace(-20, 170)), new MapProjection.AzimuthalEqualArea(AMSTERDAM),
            new MapProjection.AzimuthalEqualArea(new GeoPlace(-20, 170)));

    /** Around the South Pole, with a bay: there, the coast turns back to the west. It starts right next to the bay. */
    private static final GeoPolygon SOUTH = GeoPolygon.of(new GeoPlace(-65, -58), new GeoPlace(-75, -70), new GeoPlace(-78, -40),
            new GeoPlace(-70, 0), new GeoPlace(-66, 90), new GeoPlace(-72, 170), new GeoPlace(-75, -120), new GeoPlace(-66, -65));
    private static final GeoPolygon FIJI = GeoPolygon.of(new GeoPlace(-30, 160), new GeoPlace(-30, -160),
            new GeoPlace(0, -170), new GeoPlace(5, 170));
    private static final GeoPolygon LAKE = GeoPolygon.of(new GeoPlace(-20, -178), new GeoPlace(-20, -172), new GeoPlace(-12, -175));

    /** The picture of an area has to agree with [GeoPolygon#contains], at every place on every map. */
    @Test
    public void testThePictureIsRightEverywhere() {
        List<GeoPolygon> areas = List.of(SOUTH, FIJI, FIJI.without(LAKE), FIJI.and(SOUTH),
                GeoPolygon.circle(AMSTERDAM, GeoPlace.EARTH_RADIUS.scaleBy(0.8)),
                GeoPolygon.circle(new GeoPlace(-52.31, -175.24), GeoPlace.EARTH_RADIUS.scaleBy(0.3)),
                GeoPolygon.of(new GeoPlace(60, 0), new GeoPlace(60, 120), new GeoPlace(60, -120)));
        Random random = new Random(1);
        for (MapProjection projection : PROJECTIONS) {
            ProjectedShapes shapes = new ProjectedShapes(projection);
            for (GeoPolygon area : areas) {
                Path2D picture = shapes.area(area);
                int inside = 0;
                int wrong = 0;
                for (int i = 0; i < 2000; i++) {
                    double x = random.nextDouble();
                    double y = random.nextDouble();
                    MapProjection.Point point = new MapProjection.Point((x - 0.5) * projection.width(), (0.5 - y) * projection.height());
                    if (projection.contains(point)) {
                        boolean real = area.contains(projection.toPlace(point));
                        inside += real ? 1 : 0;
                        wrong += picture.contains(x, y) != real ? 1 : 0;
                    }
                }
                assertTrue(inside > 5, "some places are inside");
                // Right on the side, a place can be on the other side of it
                assertTrue(wrong <= 4, wrong + " of 2000 places are wrong for " + area + " on " + projection);
            }
        }
    }

    @Test
    public void testLinesAreCutOnlyAtTheEdge() {
        GeoPlace vancouver = new GeoPlace(49.19, -123.18);
        GeoPlace sydney = new GeoPlace(-33.9, 151.2);
        for (MapProjection projection : PROJECTIONS) {
            ProjectedShapes shapes = new ProjectedShapes(projection);
            for (List<GeoPlace> route : List.of(List.of(vancouver, sydney), List.of(AMSTERDAM, vancouver),
                    // Over the North Pole, and through the place opposite of Amsterdam
                    List.of(new GeoPlace(60, 20), new GeoPlace(70, -160)),
                    List.of(new GeoPlace(-52.31, 160), new GeoPlace(-52.31, -150), new GeoPlace(-20, -175.24), new GeoPlace(-80, -175.24)))) {
                assertTrue(longestPiece(shapes.line(route)) < 0.1, route + " on " + projection);
            }
        }
    }

    @Test
    public void testTheShortestWayFromTheMiddleIsStraight() {
        ProjectedShapes shapes = new ProjectedShapes(new MapProjection.AzimuthalEquidistant(AMSTERDAM));
        GeoPlace vancouver = new GeoPlace(49.19, -123.18);
        Point2D end = shapes.point(vancouver);
        double[] at = new double[6];
        int points = 0;
        for (PathIterator i = shapes.line(List.of(AMSTERDAM, vancouver)).getPathIterator(null); !i.isDone(); i.next()) {
            i.currentSegment(at);
            double off = (at[0] - 0.5) * (end.getY() - 0.5) - (at[1] - 0.5) * (end.getX() - 0.5);
            assertEquals(0, off, 1e-9);
            points++;
        }
        assertTrue(points > 10);
        assertEquals(vancouver.distanceTo(AMSTERDAM).si() / GeoPlace.EARTH_RADIUS.si() / (2 * Math.PI), end.distance(0.5, 0.5), 1e-9);
    }

    @Test
    public void testAcrossTheDateLineTheLineGoesOn() {
        ProjectedShapes shapes = new ProjectedShapes(new MapProjection.Equirectangular());
        Path2D line = shapes.line(List.of(new GeoPlace(0, 170), new GeoPlace(0, -170)));
        assertEquals(350 / 360.0, line.getBounds2D().getMinX(), 1e-9);
        assertEquals(370 / 360.0, line.getBounds2D().getMaxX(), 1e-9);
    }

    private static double longestPiece(Path2D path) {
        double longest = 0;
        double x = 0;
        double y = 0;
        double[] at = new double[6];
        for (PathIterator i = path.getPathIterator(null); !i.isDone(); i.next()) {
            if (i.currentSegment(at) == PathIterator.SEG_LINETO) {
                longest = Math.max(longest, Math.hypot(at[0] - x, at[1] - y));
            }
            x = at[0];
            y = at[1];
        }
        return longest;
    }
}
