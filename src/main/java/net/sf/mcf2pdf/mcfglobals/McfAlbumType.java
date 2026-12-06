/*******************************************************************************
 * ${licenseText}     
 *******************************************************************************/
package net.sf.mcf2pdf.mcfglobals;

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

}
