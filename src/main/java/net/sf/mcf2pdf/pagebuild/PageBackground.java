/*******************************************************************************
 * ${licenseText}
 *******************************************************************************/
package net.sf.mcf2pdf.pagebuild;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.image.WritableRaster;
import java.io.File;
import java.io.IOException;
import java.io.Writer;
import java.util.List;

import net.sf.mcf2pdf.mcfelements.McfBackground;
import net.sf.mcf2pdf.mcfelements.McfPage;
import net.sf.mcf2pdf.mcfelements.util.ImageUtil;
import net.sf.mcf2pdf.mcfglobals.McfAlbumType;


public class PageBackground implements PageDrawable {

	private static final String FLYLEAF_DESIGN_ELEMENT_ID = "99";

	private List<? extends McfBackground> leftBg;

	private List<? extends McfBackground> rightBg;

	/** Vertical spread (wall calendar): the first list is the top page, the second the bottom page. */
	private boolean stacked;

	/** One page printed on its own (cards): the background covers the whole page. */
	private boolean single;

	public PageBackground(List<? extends McfBackground> leftBg,
			List<? extends McfBackground> rightBg) {
		this.leftBg = leftBg;
		this.rightBg = rightBg;
	}

	public PageBackground(List<? extends McfBackground> topBg,
			List<? extends McfBackground> bottomBg, boolean stacked) {
		this(topBg, bottomBg);
		this.stacked = stacked;
	}

	/** Background of a page that is printed on its own, without a facing page. */
	public static PageBackground single(List<? extends McfBackground> bg) {
		PageBackground result = new PageBackground(bg, java.util.Collections.<McfBackground>emptyList());
		result.single = true;
		return result;
	}

	@Override
	public boolean isVectorGraphic() {
		return false;
	}

	@Override
	public void renderAsSvgElement(Writer writer, PageRenderContext context) throws IOException {
		throw new UnsupportedOperationException();
	}

	@Override
	public BufferedImage renderAsBitmap(PageRenderContext context,
			Point drawOffsetPixels, int widthPX, int heightPX) throws IOException {
		Resolved left = resolveBackground(leftBg, context);
		Resolved right = resolveBackground(rightBg, context);

		BufferedImage img = new BufferedImage(widthPX, heightPX, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g2d = img.createGraphics();
		g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);

		boolean legacyWhole = left != null && right != null && left.file != null && left.file.equals(right.file)
				&& left.bg.getAlignment() == 0 && right.bg.getAlignment() == 0;
		if (single) {
			if (left != null) {
				drawBackground(left, g2d, 0, 0, img.getWidth(), img.getHeight(), false, false);
			}
		}
		else if (stacked) {
			if (left != null) {
				drawBackground(left, g2d, 0, 0, img.getWidth(), img.getHeight() / 2, false, false);
			}
			if (right != null) {
				int half = img.getHeight() / 2;
				drawBackground(right, g2d, 0, half, img.getWidth(), img.getHeight() - half, false, false);
			}
		}
		else if (legacyWhole) {
			// no alignment information: draw the background image on whole page
			drawBackground(left, g2d, 0, 0, img.getWidth(), img.getHeight(), false, false);
		}
		else {
			if (left != null) {
				drawBackground(left, g2d, 0, 0, img.getWidth() / 2, img.getHeight(), bleedPixels(left, context),
						true, false);
			}
			if (right != null) {
				drawBackground(right, g2d, img.getWidth() / 2, 0, img.getWidth() / 2, img.getHeight(),
						bleedPixels(right, context), true, true);
			}
		}

		g2d.dispose();
		return img;
	}

	private void drawBackground(Resolved r, Graphics2D g2d, int x, int y, int width, int height,
			boolean useAlignment, boolean rightPage) throws IOException {
		drawBackground(r, g2d, x, y, width, height, 0, useAlignment, rightPage);
	}

	private void drawBackground(Resolved r, Graphics2D g2d, int x, int y, int width, int height, int bleed,
			boolean useAlignment, boolean rightPage) throws IOException {
		if (r.file == null) {
			g2d.setColor(r.bg.getPage().getFotobook().getFlyleafColor());
			g2d.fillRect(x, y, width, height);
			return;
		}
		BufferedImage img = ImageUtil.readImage(r.file);
		if (img == null) {
			throw new IOException("Could not read image file: " + r.file.getAbsolutePath());
		}
		img = rotateQuarterTurns(img, r.bg.getRotation());
		if (isMulticolor(r.hue, r.fading)) {
			img = recolor(img, r.hue, r.fading);
		}

		int[] src = useAlignment
				? computeSourceRect(img.getWidth(), img.getHeight(), width, height, bleed, r.bg.getAlignment(), rightPage)
				: computeCenterCover(img.getWidth(), img.getHeight(), width, height);

		g2d.drawImage(img, x, y, x + width, y + height, src[0], src[1], src[0] + src[2], src[1] + src[3], null);
	}

	/** Centre cover-crop of the image to the target aspect ratio: {sx, sy, sw, sh}. */
	static int[] computeCenterCover(int imgW, int imgH, int tgtW, int tgtH) {
		float tgtRatio = tgtW / (float)tgtH;
		float imgRatio = imgW / (float)imgH;
		float scale;
		boolean xVar;
		if (imgRatio > tgtRatio) {
			scale = tgtH / (float)imgH;
			xVar = true;
		}
		else {
			scale = tgtW / (float)imgW;
			xVar = false;
		}
		int sx = (int)(xVar ? ((imgW - (tgtW / scale)) / 2) : 0);
		int sy = (int)(xVar ? 0 : ((imgH - (tgtH / scale)) / 2));
		return new int[] { sx, sy, (int)(tgtW / scale), (int)(tgtH / scale) };
	}

	/** Same as {@link #computeSourceRect(int, int, int, int, int, int, boolean)} without bleed. */
	static int[] computeSourceRect(int imgW, int imgH, int pageW, int pageH, int alignment, boolean rightPage) {
		return computeSourceRect(imgW, imgH, pageW, pageH, 0, alignment, rightPage);
	}

	/**
	 * Placement of a spread background as in CEWE 8.1.3
	 * (<code>CWGraphicsBackground::clippedBackgroundRect</code>): the image is
	 * centre-cropped to the aspect ratio of the whole spread including the bleed
	 * on all sides. A page including its bleed takes the left, centre or right part
	 * of that crop, from its top edge. Only the trimmed page is returned, so the
	 * left and right page join at the fold. Alignment 4 (automatic) is left for the
	 * left page and right for the right page; 0 or unknown values are treated as centre.
	 *
	 * @param pageW Trimmed page width, in any unit.
	 * @param pageH Trimmed page height, in the same unit.
	 * @param bleed Bleed on each side of the page, in the same unit.
	 * @return {sx, sy, sw, sh} in image pixels
	 */
	static int[] computeSourceRect(int imgW, int imgH, int pageW, int pageH, int bleed, int alignment,
			boolean rightPage) {
		double availW = 2.0 * pageW + 2.0 * bleed;
		double availH = pageH + 2.0 * bleed;
		double availRatio = availW / availH;
		int cropW;
		int cropH;
		if (availRatio <= imgW / (double)imgH) {
			cropW = (int)(imgH * availRatio);
			cropH = imgH;
		}
		else {
			cropW = imgW;
			cropH = (int)(imgW / availRatio);
		}
		int visibleX = imgW / 2 - cropW / 2;
		int visibleY = imgH / 2 - cropH / 2;
		double scale = cropW / availW;
		double pageWithBleedW = (pageW + 2.0 * bleed) * scale;
		int effective = alignment == 4 ? (rightPage ? 3 : 1) : alignment;
		double offset;
		switch (effective) {
		case 1:
			offset = 0;
			break;
		case 3:
			offset = cropW - pageWithBleedW;
			break;
		default:
			offset = (cropW - pageWithBleedW) / 2;
			break;
		}
		double inset = bleed * scale;
		return new int[] { (int)Math.round(visibleX + offset + inset), (int)Math.round(visibleY + inset),
				(int)Math.round(pageW * scale), (int)Math.round(pageH * scale) };
	}

	/**
	 * Bleed around an interior page. Cover backgrounds are fitted to the cover
	 * size of the project, which already contains the wrap: measured against
	 * CEWE 8.1.3 views of ALB29, ALB15 and ALB35 covers, their placement has no
	 * additional bleed (<code>bleedmargincover</code> is not applied).
	 */
	private static int bleedPixels(Resolved r, PageRenderContext context) {
		McfAlbumType albumType = context.getAlbumType();
		String type = r.bg.getPage() == null ? null : r.bg.getPage().getType();
		boolean interior = type != null && (McfPage.CONTENT.matcher(type).matches() || McfPage.EMPTY.matcher(type).matches());
		if (albumType == null || !interior) {
			return 0;
		}
		return context.toPixel(albumType.getBleedMargin() / 10.0f);
	}

	/** hue and fading exist as a pair only on multicolor backgrounds; -1 means not multicolor. */
	static boolean isMulticolor(int hue, int fading) {
		return hue >= 0 && fading >= 0 && !(hue == 0 && fading == 0);
	}

	/** Rotates clockwise by multiples of 90 degrees; any other value is ignored like CEWE does. */
	public static BufferedImage rotateQuarterTurns(BufferedImage image, int rotation) {
		int r = ((rotation % 360) + 360) % 360;
		if (r % 90 != 0 || r == 0) {
			return image;
		}
		int w = image.getWidth();
		int h = image.getHeight();
		boolean swap = r != 180;
		BufferedImage res = new BufferedImage(swap ? h : w, swap ? w : h, BufferedImage.TYPE_INT_ARGB);
		for (int x = 0; x < w; x++) {
			for (int y = 0; y < h; y++) {
				int rgb = image.getRGB(x, y);
				switch (r) {
				case 90:
					res.setRGB(h - 1 - y, x, rgb);
					break;
				case 180:
					res.setRGB(w - 1 - x, h - 1 - y, rgb);
					break;
				default:
					res.setRGB(y, w - 1 - x, rgb);
					break;
				}
			}
		}
		return res;
	}

	/**
	 * CEWE multicolor recolouring: the hue of every pixel is replaced, saturation and value are kept. Fading 0-2
	 * shifts the saturation right by the fading value, fading 3-5 scales it so that the most saturated pixel ends
	 * at 180, 90 or 45 (of 255).
	 */
	static BufferedImage recolor(BufferedImage image, int hueDegrees, int fading) {
		int width = image.getWidth();
		int height = image.getHeight();
		float hue = (hueDegrees % 360) / 360.0f;
		int[] sat = new int[width * height];
		int[] val = new int[width * height];
		int[] alpha = new int[width * height];
		float[] hsb = new float[3];
		int maxS = 0;
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				int argb = image.getRGB(x, y);
				Color.RGBtoHSB((argb >> 16) & 0xff, (argb >> 8) & 0xff, argb & 0xff, hsb);
				int i = y * width + x;
				sat[i] = Math.round(hsb[1] * 255);
				val[i] = Math.round(hsb[2] * 255);
				alpha[i] = argb >>> 24;
				maxS = Math.max(maxS, sat[i]);
			}
		}

		BufferedImage res = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				int i = y * width + x;
				int s = fadeSaturation(sat[i], maxS, fading);
				int rgb = Color.HSBtoRGB(hue, s / 255.0f, val[i] / 255.0f) & 0x00ffffff;
				res.setRGB(x, y, (alpha[i] << 24) | rgb);
			}
		}
		return res;
	}

	static int fadeSaturation(int s, int maxS, int fading) {
		if (fading <= 2) {
			return s >> fading;
		}
		if (maxS <= 0) {
			return 0;
		}
		double factor = Math.pow(2, 3 - fading);
		return Math.min(255, (int)Math.floor(s * factor * 180 / maxS));
	}

	private static class Resolved {
		final File file;
		final McfBackground bg;
		final int hue;
		final int fading;

		Resolved(File file, McfBackground bg) {
			this(file, bg, bg.getHue(), bg.getFading());
		}

		Resolved(File file, McfBackground bg, int hue, int fading) {
			this.file = file;
			this.bg = bg;
			this.hue = hue;
			this.fading = fading;
		}
	}

	private static final java.util.regex.Pattern TEMPLATE_NAME =
			java.util.regex.Pattern.compile("([a-zA-Z0-9_]+)((?:,[a-zA-Z]+=[^,]*)*),normal(,.*)?");

	/** Template id, hue and fading of a <code>templatename</code> such as <code>6544,hue=210,fading=2,normal,</code>. */
	static String[] parseTemplateName(String templateName) {
		if (templateName == null) {
			return null;
		}
		java.util.regex.Matcher m = TEMPLATE_NAME.matcher(templateName);
		if (!m.matches()) {
			return null;
		}
		String hue = null;
		String fading = null;
		for (String parameter : m.group(2).split(",")) {
			if (parameter.startsWith("hue=")) {
				hue = parameter.substring(4);
			}
			else if (parameter.startsWith("fading=")) {
				fading = parameter.substring(7);
			}
		}
		return new String[] { m.group(1), hue, fading };
	}

	private static int parseInt(String value, int fallback) {
		try {
			return value == null ? fallback : Integer.parseInt(value.trim());
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	/** Backgrounds of layer type 1 are preferred, as CEWE only loads those; others are a fallback for old files. */
	private Resolved resolveBackground(List<? extends McfBackground> bgs, PageRenderContext context) {
		Resolved r = resolveBackground(bgs, context, true);
		return r != null ? r : resolveBackground(bgs, context, false);
	}

	private Resolved resolveBackground(List<? extends McfBackground> bgs, PageRenderContext context,
			boolean typeOneOnly) {
		for (McfBackground bg : bgs) {
			// layout="1" backgrounds are page layout schemas (e.g. fotobook_full_landscape_47), not pictures
			if (bg.getLayout() != 0) {
				continue;
			}
			if ((bg.getType() == 1) != typeOneOnly) {
				continue;
			}
			if (FLYLEAF_DESIGN_ELEMENT_ID.equals(bg.getDesignElementId())
					&& bg.getPage().getType() != null
					&& McfPage.EMPTY.matcher(bg.getPage().getType()).matches())
				return new Resolved(null, bg);
			String tn = bg.getTemplateName();
			String designElementId = bg.getDesignElementId();
			int hue = bg.getHue();
			int fading = bg.getFading();
			if (designElementId != null) {
				tn = designElementId;
			} else {
				String[] template = parseTemplateName(tn);
				if (template == null)
					continue;
				tn = template[0];
				if (!isMulticolor(hue, fading)) {
					hue = parseInt(template[1], -1);
					fading = parseInt(template[2], -1);
				}
			}
			File f = context.getBackgroundImage(tn);
			if (f != null && isMulticolor(hue, fading)) {
				if (Boolean.FALSE.equals(context.isMulticolorBackground(tn))) {
					hue = -1;
					fading = -1;
				}
				else {
					String sourceId = context.getMulticolorSourceId(tn);
					File source = sourceId == null ? null : context.getBackgroundImage(sourceId);
					if (source != null) {
						f = source;
					}
				}
			}
			if (f == null) {
				f = context.getBackgroundColor(tn);
			}
			if (f == null)
				context.getLog().warn("Background not found for page " + bg.getPage().getPageNr() + ": " + tn);
			else
				return new Resolved(f, bg, hue, fading);
		}
		return null;
	}

	@Override
	public int getZPosition() {
		return 0;
	}

	@Override
	public float getLeftMM() {
		return 0;
	}

	@Override
	public float getTopMM() {
		return 0;
	}

}
