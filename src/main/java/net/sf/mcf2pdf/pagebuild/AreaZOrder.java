/*******************************************************************************
 * ${licenseText}
 *******************************************************************************/
package net.sf.mcf2pdf.pagebuild;

import java.awt.Point;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.sf.mcf2pdf.mcfelements.McfArea;

/**
 * Paint order of the areas of one page, as the CEWE editor (8.x) establishes it
 * when it loads a project. CEWE sorts the areas by their stored
 * <code>zposition</code> and renumbers them within groups of area types, each
 * group starting at its own minimum: images, cliparts, SVG and map areas from
 * 100, calendars from 800, spine logos from 6999, texts and spine texts from
 * 7000, QR codes from 10000. A text therefore stays above photos and cliparts
 * even when the project stores a lower <code>zposition</code> for it, as
 * template-generated designs do.
 */
public final class AreaZOrder {

	private AreaZOrder() {
	}

	/** Group key and minimum z position of an area type, as CEWE groups them. */
	private record Group(String key, int minimum) {
	}

	private static Group group(String areaType) {
		String type = areaType == null ? "" : areaType.toLowerCase(Locale.ROOT);
		switch (type) {
		case "imagearea":
		case "clipartarea":
		case "svgarea":
		case "osm":
		case "nullarea":
			return new Group("content", 100);
		case "textarea":
		case "freetextarea":
			return new Group("text", 7000);
		case "spinetextarea":
			return new Group("spinetext", 7000);
		case "spinelogoarea":
			return new Group("spinelogo", 6999);
		case "calendariumarea":
		case "calendararea":
			return new Group("calendar", 800);
		case "qrcodearea":
			return new Group("qrcode", 10000);
		case "smartlayoutarea":
			return new Group("smartlayout", 95);
		case "cewebackgroundarea":
			return new Group("cewebackground", 5);
		case "imagebackgroundarea":
			return new Group("imagebackground", 0);
		default:
			return new Group(type, 1);
		}
	}

	/**
	 * Returns the normalized z position of each of the given areas: in order of
	 * the stored z position (document order for equal values), every area gets
	 * one more than the previous area of its group, at least the group minimum.
	 */
	public static Map<McfArea, Integer> normalize(List<? extends McfArea> areas) {
		List<McfArea> sorted = new ArrayList<McfArea>(areas);
		sorted.sort(Comparator.comparingInt(McfArea::getZPosition));
		Map<String, Integer> highest = new HashMap<String, Integer>();
		Map<McfArea, Integer> result = new IdentityHashMap<McfArea, Integer>();
		for (McfArea area : sorted) {
			Group g = group(area.getAreaType());
			int z = Math.max(highest.getOrDefault(g.key(), 0) + 1, g.minimum());
			highest.put(g.key(), z);
			result.put(area, z);
		}
		return result;
	}

	/** Gives a drawable the paint position of its area. */
	public static PageDrawable withZPosition(PageDrawable drawable, int zPosition) {
		return new PageDrawable() {
			@Override
			public boolean isVectorGraphic() {
				return drawable.isVectorGraphic();
			}

			@Override
			public void renderAsSvgElement(Writer writer, PageRenderContext context) throws IOException {
				drawable.renderAsSvgElement(writer, context);
			}

			@Override
			public BufferedImage renderAsBitmap(PageRenderContext context, Point drawOffsetPixels, int widthPX,
					int heightPX) throws IOException {
				return drawable.renderAsBitmap(context, drawOffsetPixels, widthPX, heightPX);
			}

			@Override
			public int getZPosition() {
				return zPosition;
			}

			@Override
			public float getLeftMM() {
				return drawable.getLeftMM();
			}

			@Override
			public float getTopMM() {
				return drawable.getTopMM();
			}
		};
	}
}
