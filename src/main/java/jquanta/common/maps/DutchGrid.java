package jquanta.common.maps;

/// A place in the grid of the Netherlands, in meters. It is called the Rijksdriehoek, or RD. Dutch maps and Dutch open data use
/// it, because in a small country it is easy to calculate with: a meter is a meter to all sides. The tower of the church of Our
/// Lady in Amersfoort is at (155000, 463000).
///
/// ```
/// GeoPlace tower = new DutchGrid(155_000, 463_000).toPlace();
/// DutchGrid back = DutchGrid.of(tower);
/// ```
///
/// It only works in the Netherlands and close to it. It is an approximation, less than one meter off: good for a map, but not
/// for someone who measures land. The official way is
/// [RDNAPTRANS](https://www.nsgi.nl/coordinatenstelsels-en-transformaties/coordinatentransformaties/rdnap-etrs89-rdnaptrans).
///
/// The formulas come from F.H. Schreutelkamp and G.L. Strang van Hees,
/// [Benaderingsformules voor de transformatie tussen RD- en WGS84-kaartcoördinaten](https://web.archive.org/web/20061020151118/http://www.dekoepel.nl/pdf/Transformatieformules.pdf),
/// published in the journal Geodesia in 2001.
///
/// @param x how far to the east, in meters: from 0 to 300 000
/// @param y how far to the north, in meters: from 300 000 to 630 000
public record DutchGrid(double x, double y) {

    /// Amersfoort.
    private static final double X = 155_000;
    private static final double Y = 463_000;
    private static final double LATITUDE = 52.15517440;
    private static final double LONGITUDE = 5.38720621;

    /// One part of a sum: factor · aᵖ · bᵠ.
    private record Term(int p, int q, double factor) {
    }

    /// K in table 4 of the article.
    private static final Term[] TO_LATITUDE = {
            new Term(0, 1, 3235.65389), new Term(2, 0, -32.58297), new Term(0, 2, -0.24750), new Term(2, 1, -0.84978),
            new Term(0, 3, -0.06550), new Term(2, 2, -0.01709), new Term(1, 0, -0.00738), new Term(4, 0, 0.00530),
            new Term(2, 3, -0.00039), new Term(4, 1, 0.00033), new Term(1, 1, -0.00012)
    };
    /// L in table 4.
    private static final Term[] TO_LONGITUDE = {
            new Term(1, 0, 5260.52916), new Term(1, 1, 105.94684), new Term(1, 2, 2.45656), new Term(3, 0, -0.81885),
            new Term(1, 3, 0.05594), new Term(3, 1, -0.05607), new Term(0, 1, 0.01199), new Term(3, 2, -0.00256),
            new Term(1, 4, 0.00128), new Term(0, 2, 0.00022), new Term(2, 0, -0.00022), new Term(5, 0, 0.00026)
    };
    /// R in table 5.
    private static final Term[] TO_X = {
            new Term(0, 1, 190094.945), new Term(1, 1, -11832.228), new Term(2, 1, -114.221), new Term(0, 3, -32.391),
            new Term(1, 0, -0.705), new Term(3, 1, -2.340), new Term(1, 3, -0.608), new Term(0, 2, -0.008),
            new Term(2, 3, 0.148)
    };
    /// S in table 5.
    private static final Term[] TO_Y = {
            new Term(1, 0, 309056.544), new Term(0, 2, 3638.893), new Term(2, 0, 73.077), new Term(1, 2, -157.984),
            new Term(3, 0, 59.788), new Term(0, 1, 0.433), new Term(2, 2, -6.439), new Term(1, 1, -0.032),
            new Term(0, 4, 0.092), new Term(1, 4, -0.054)
    };

    /// Makes the place.
    ///
    /// @throws IllegalArgumentException if it is not in or close to the Netherlands
    public DutchGrid {
        if (!(x >= 0 && x <= 300_000 && y >= 300_000 && y <= 630_000)) {
            throw new IllegalArgumentException("The Dutch grid goes from 0 to 300 000 to the east and from 300 000 to 630 000 to the "
                    + "north, so there is no (" + x + ", " + y + ")" + (x > y ? ". Did you mix up x and y?" : ""));
        }
    }

    /// This place in the Dutch grid.
    ///
    /// @throws IllegalArgumentException if it is not in or close to the Netherlands
    public static DutchGrid of(GeoPlace place) {
        double[] found = new double[2];
        find(place.latitude(), place.longitude(), found);
        return new DutchGrid(found[0], found[1]);
    }

    /// Puts the x and the y of a place in found, also when it is a bit outside the grid.
    static void find(double latitude, double longitude, double[] found) {
        double north = 0.36 * (latitude - LATITUDE);
        double east = 0.36 * (longitude - LONGITUDE);
        found[0] = X + sum(TO_X, north, east);
        found[1] = Y + sum(TO_Y, north, east);
    }

    /// The same place, with its latitude and longitude.
    public GeoPlace toPlace() {
        double east = (x - X) / 100_000;
        double north = (y - Y) / 100_000;
        return new GeoPlace(LATITUDE + sum(TO_LATITUDE, east, north) / 3600, LONGITUDE + sum(TO_LONGITUDE, east, north) / 3600);
    }

    private static double sum(Term[] terms, double a, double b) {
        // A map asks this for millions of places, and Math.pow is slow
        double[] powersOfA = {1, a, a * a, a * a * a, a * a * a * a, a * a * a * a * a};
        double[] powersOfB = {1, b, b * b, b * b * b, b * b * b * b};
        double sum = 0;
        for (Term term : terms) {
            sum += term.factor * powersOfA[term.p] * powersOfB[term.q];
        }
        return sum;
    }
}
