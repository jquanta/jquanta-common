package jquanta.common.maps;

import org.jxmapviewer.viewer.TileFactoryInfo;

import java.util.List;
import java.util.Locale;

/// Who makes the map. A map comes in square pictures, called tiles. Every zoom level has its own tiles.
enum MapSource {

    MAPBOX_OUTDOORS(512, "https://api.mapbox.com/styles/v1/mapbox/outdoors-v12/tiles/512/%d/%d/%d@2x", List.of(
            new Link("© Mapbox", "https://www.mapbox.com/about/maps/"),
            new Link("© OpenStreetMap", "https://www.openstreetmap.org/copyright"),
            new Link("Improve this map", "https://apps.mapbox.com/feedback/#/%2$.4f/%1$.4f/%3$d"))),

    OPENSTREETMAP(256, "https://tile.openstreetmap.org/%d/%d/%d.png", List.of(
            new Link("© OpenStreetMap contributors", "https://www.openstreetmap.org/copyright")));

    /// Thanks to the makers of the map.
    record Link(String text, String address) {

        /// Some addresses have room for the place that you are looking at.
        String address(GeoPlace place, int level) {
            return String.format(Locale.ROOT, address, place.latitude(), place.longitude(), level);
        }

        /// Thanks to the makers of the data on the map.
        static Link toData(String text, String address) {
            if (text.isBlank() || !address.matches("https?://\\S+")) {
                throw new IllegalArgumentException("Thank the makers with a text and an address that starts with https://, not \""
                        + text + "\" and \"" + address + "\"");
            }
            return new Link(text, address);
        }
    }

    /// At the closest zoom level, the whole world is this many pixels wide. It is the same for all sources.
    static final int LARGEST_WORLD = 1 << 27;
    /// The farthest zoom level. The whole world is 1024 pixels wide then.
    static final int FARTHEST = 17;

    private final int tileSize;
    private final String address;
    private final List<Link> links;

    MapSource(int tileSize, String address, List<Link> links) {
        this.tileSize = tileSize;
        this.address = address;
        this.links = links;
    }

    List<Link> links() {
        return links;
    }

    /// The zoom level as the source counts it. JXMapViewer2 counts the other way: there, 0 is the closest.
    int level(int zoom) {
        return Integer.numberOfTrailingZeros(LARGEST_WORLD / tileSize) - zoom;
    }

    TileFactoryInfo info() {
        return new TileFactoryInfo(name(), 0, FARTHEST, level(0), tileSize, true, true, address, "x", "y", "z") {
            @Override
            public String getTileUrl(int x, int y, int zoom) {
                return String.format(Locale.ROOT, address, level(zoom), x, y);
            }
        };
    }
}
