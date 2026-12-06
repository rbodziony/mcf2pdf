package net.sf.mcf2pdf.pagebuild;

import java.awt.Point;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.w3c.dom.svg.SVGDocument;

import net.sf.mcf2pdf.calendar.LegacyCalendarSvg;
import net.sf.mcf2pdf.mcfelements.impl.McfSvgCalendarImpl;

/**
 * Renders an SVG area outside calendars, e.g. the face of a playing card: either the
 * SVG document embedded in the project or the referenced file from
 * <code>photofun/SVGPlayingCards</code>.
 */
public final class PageSvgArea implements PageDrawable {

    private final McfSvgCalendarImpl svg;

    public PageSvgArea(McfSvgCalendarImpl svg) {
        this.svg = svg;
    }

    /** Whether the area contains an embedded document or names a file. */
    public static boolean hasSource(McfSvgCalendarImpl svg) {
        return !isBlank(svg.getSvgDocument()) || !isBlank(svg.getFileName());
    }

    @Override public float getLeftMM() { return svg.getArea().getLeft() / 10f; }
    @Override public float getTopMM() { return svg.getArea().getTop() / 10f; }
    @Override public int getZPosition() { return svg.getArea().getZPosition(); }
    @Override public boolean isVectorGraphic() { return false; }
    @Override public void renderAsSvgElement(Writer writer, PageRenderContext context) { throw new UnsupportedOperationException(); }

    @Override
    public BufferedImage renderAsBitmap(PageRenderContext context, Point offset, int width, int height)
            throws IOException {
        String source = svg.getSvgDocument();
        String description = "embedded SVG";
        if (isBlank(source)) {
            File file = context.getPlayingCardResource(svg.getFileName());
            if (file == null) {
                throw new IOException("SVG file not found: " + svg.getFileName());
            }
            source = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            description = "SVG file " + svg.getFileName();
        }
        // Without date placeholders this only declares the namespaces CEWE omits and
        // removes editor-only layers and metadata.
        SVGDocument document = LegacyCalendarSvg.prepare(source, "", null, null, null);
        return PageLegacyCalendar.rasterize(document, svg.getArea(), context, offset, description);
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
