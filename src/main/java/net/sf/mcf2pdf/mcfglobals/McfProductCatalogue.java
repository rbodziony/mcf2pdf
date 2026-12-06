/*******************************************************************************
 * ${licenseText}
 * All rights reserved. This file is made available under the terms of the 
 * Common Development and Distribution License (CDDL) v1.0 which accompanies 
 * this distribution, and is available at 
 * http://www.opensource.org/licenses/cddl1.txt     
 *******************************************************************************/
package net.sf.mcf2pdf.mcfglobals;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Vector;

import net.sf.mcf2pdf.mcfelements.util.DigesterUtil;
import net.sf.mcf2pdf.mcfglobals.impl.McfAlbumTypeImpl;
import net.sf.mcf2pdf.mcfglobals.impl.McfProductCatalogueImpl;

import org.apache.commons.digester3.Digester;
import org.xml.sax.SAXException;

/**
 * TODO
 */
public abstract class McfProductCatalogue {

	public static enum CatalogueVersion {
		PRE_V6, V6;
	}

	public abstract McfAlbumType getAlbumType(String name);

	public abstract boolean isEmpty();

	/** Fill missing binding geometry from matching legacy products. */
	public abstract void fillBindingMetadataFrom(McfProductCatalogue legacy);

	public static McfProductCatalogue read(InputStream in, CatalogueVersion version) throws IOException, SAXException {
		if (version == CatalogueVersion.V6) {
			return readV6(in);
		}

		// PRE_V6
		Digester digester = new Digester();
		digester.addObjectCreate("fotobookdefinitions", McfProductCatalogueImpl.class);
		digester.addObjectCreate("fotobookdefinitions/album", McfAlbumTypeImpl.class);
		DigesterUtil.addSetProperties(digester, "fotobookdefinitions/album", getAlbumSpecialAttributes());
		DigesterUtil.addSetProperties(digester, "fotobookdefinitions/album/usablesize", getUsableSizeAttributes());
		addSpineRules(digester, "fotobookdefinitions/album/spines/spine");
		digester.addSetNext("fotobookdefinitions/album", "addAlbumType");

		return digester.parse(in);
	}

	private static McfProductCatalogue readV6(InputStream in) throws IOException, SAXException {
		Digester digester = new Digester();
		digester.addObjectCreate("description", McfProductCatalogueImpl.class);
		digester.addObjectCreate("description/product", McfAlbumTypeImpl.class);
		DigesterUtil.addSetProperties(digester, "description/product", getAlbumSpecialAttributes());
		DigesterUtil.addSetProperties(digester, "description/product/usablesize", getUsableSizeAttributes());
		digester.addCallMethod("description/product/productionnumbering", "setProductionNumbering", 0);
		String surrounding = "description/product/surroundings/surrounding";
		digester.addCallMethod(surrounding, "readSurrounding", 3);
		digester.addCallParam(surrounding, 0, "type");
		digester.addCallParam(surrounding, 1, "pageType");
		digester.addCallParam(surrounding, 2, "hasbindingshade");
		addSpineRules(digester, "description/product/spines/spine");
		digester.addSetNext("description/product", "addAlbumType");

		return digester.parse(in);
	}

	private static void addSpineRules(Digester digester, String path) {
		digester.addCallMethod(path, "addSpine", 2);
		digester.addCallParam(path, 0, "pages");
		digester.addCallParam(path, 1, "width");
	}

	private static List<String[]> getAlbumSpecialAttributes() {
		List<String[]> result = new Vector<String[]>();
		result.add(new String[] { "safetymargin", "safetyMargin" });
		result.add(new String[] { "bleedmargin", "bleedMargin" });
		result.add(new String[] { "normalpagehorizontalclamp", "normalPageHorizontalClamp" });
		result.add(new String[] { "coverextrahorizontal", "coverExtraHorizontal" });
		result.add(new String[] { "coverextravertical", "coverExtraVertical" });
		result.add(new String[] { "bleedmargincover", "bleedMarginCover" });
		// "class" would otherwise collide with Object.getClass()
		result.add(new String[] { "class", "productClass" });
		return result;
	}

	private static List<String[]> getUsableSizeAttributes() {
		List<String[]> result = new Vector<String[]>();
		result.add(new String[] { "width", "usableWidth" });
		result.add(new String[] { "height", "usableHeight" });
		return result;
	}

}
