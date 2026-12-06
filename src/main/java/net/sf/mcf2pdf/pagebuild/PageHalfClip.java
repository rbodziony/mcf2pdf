/*******************************************************************************
 * ${licenseText}
 *******************************************************************************/
package net.sf.mcf2pdf.pagebuild;

import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.Writer;

/**
 * Restricts a drawable to one half of a double page. Album spreads next to a
 * flyleaf (an <code>emptypage</code> record) only print one half; areas whose
 * coordinates cross the fold must not cover the flyleaf.
 */
public class PageHalfClip implements PageDrawable {

	private final PageDrawable delegate;

	private final boolean keepRightHalf;

	/**
	 * @param delegate Drawable to restrict.
	 * @param keepRightHalf <code>true</code> to keep only the right half of the
	 * spread, <code>false</code> to keep only the left half.
	 */
	public PageHalfClip(PageDrawable delegate, boolean keepRightHalf) {
		this.delegate = delegate;
		this.keepRightHalf = keepRightHalf;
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
	public BufferedImage renderAsBitmap(PageRenderContext context, Point drawOffsetPixels,
			int widthPX, int heightPX) throws IOException {
		BufferedImage img = delegate.renderAsBitmap(context, drawOffsetPixels, widthPX, heightPX);
		if (img == null) {
			return null;
		}
		// same fold position as PageBackground and the split output
		int fold = widthPX / 2;
		int originX = context.toPixel(delegate.getLeftMM()) + drawOffsetPixels.x;
		int keepFrom = keepRightHalf ? fold - originX : Integer.MIN_VALUE;
		int keepTo = keepRightHalf ? Integer.MAX_VALUE : fold - originX;
		int from = Math.max(0, keepFrom);
		int to = Math.min(img.getWidth(), keepTo);
		if (from == 0 && to == img.getWidth()) {
			return img;
		}
		BufferedImage clipped = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
		if (to > from) {
			Graphics2D g = clipped.createGraphics();
			g.setClip(from, 0, to - from, img.getHeight());
			g.drawImage(img, 0, 0, null);
			g.dispose();
		}
		return clipped;
	}

	@Override
	public int getZPosition() {
		return delegate.getZPosition();
	}

	@Override
	public float getLeftMM() {
		return delegate.getLeftMM();
	}

	@Override
	public float getTopMM() {
		return delegate.getTopMM();
	}

}
