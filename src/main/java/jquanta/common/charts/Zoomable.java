package jquanta.common.charts;

import java.awt.geom.Point2D;

/// Something that can zoom and move. [PanZoom] is one, but a chart or a 3D picture can do it in its own way, and still get the
/// same keys and buttons from [PanZoom#addKeys] and [PanZoom#buttons].
interface Zoomable {

    /// Makes everything larger by this factor, and keeps this pixel where it is. Less than 1 makes it smaller.
    void zoom(double factor, Point2D toward);

    /// Moves everything so many pixels to the right and down.
    void pan(double pixelsRight, double pixelsDown);

    /// Back to how it was at the start.
    void reset();
}
