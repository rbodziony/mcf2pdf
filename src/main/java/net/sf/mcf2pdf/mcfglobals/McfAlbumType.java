/*******************************************************************************
 * ${licenseText}     
 *******************************************************************************/
package net.sf.mcf2pdf.mcfglobals;

import java.util.List;
import java.util.OptionalInt;

/**
 * TODO comment
 */
public interface McfAlbumType {

	public String getName();

	public int getSafetyMargin();

	public int getBleedMargin();

	public int getNormalPageHorizontalClamp();

	public int getUsableWidth();

	public int getUsableHeight();

	public int getBleedMarginCover();

	public int getCoverExtraVertical();

	public int getCoverExtraHorizontal();

	public int getSpineWidth(int normalPageCount);

	public String getBinding();

	public String getPageBinding();

	public boolean hasUnshadedPhotoPaperSurrounding();

	/** The declared horizontal wrap per cover part, in tenths of a millimeter. */
	public OptionalInt getDeclaredCoverExtraHorizontal();

	/** The declared spine width for this page count, in tenths of a millimeter. */
	public OptionalInt getDeclaredSpineWidth(int normalPageCount);

	/** The product class (<code>class</code> attribute), e.g. <code>card</code> or <code>playing_card</code>. */
	public String getProductClass();

	/**
	 * The production order of the page records (<code>productionnumbering</code>): for each
	 * record, in project order, its 1-based position in production. Empty if not declared.
	 */
	public List<Integer> getProductionNumbering();

	/**
	 * Whether every page record is printed as a separate sheet side, without spreads:
	 * folded cards (<code>card</code>), playing cards (<code>playing_card</code>),
	 * photo gifts such as mugs (<code>simple_gift</code>) and puzzles (<code>puzzle</code>).
	 */
	public default boolean isSinglePageProduct() {
		String c = getProductClass();
		return "card".equals(c) || "playing_card".equals(c) || "simple_gift".equals(c) || "puzzle".equals(c);
	}

}
