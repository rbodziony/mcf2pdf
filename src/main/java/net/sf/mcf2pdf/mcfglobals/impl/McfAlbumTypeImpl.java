/*******************************************************************************
 * ${licenseText}
 * All rights reserved. This file is made available under the terms of the 
 * Common Development and Distribution License (CDDL) v1.0 which accompanies 
 * this distribution, and is available at 
 * http://www.opensource.org/licenses/cddl1.txt     
 *******************************************************************************/
package net.sf.mcf2pdf.mcfglobals.impl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

import net.sf.mcf2pdf.mcfglobals.McfAlbumType;


public class McfAlbumTypeImpl implements McfAlbumType {
	
	private String name;
	
	private int safetyMargin;
	
	private int bleedMargin;
	
	private int normalPageHorizontalClamp;
	
	private int usableWidth;
	
	private int usableHeight;
	
	private int bleedMarginCover;
	
	private int coverExtraVertical;
	
	private Integer coverExtraHorizontal;

	private String binding;

	private String pageBinding;

	private boolean unshadedPhotoPaperSurrounding;

	private String productClass;

	private List<Integer> productionNumbering = Collections.emptyList();
	
	// active catalogues of CEWE 8 omit the bleed of some products; it is then taken from products/legacy
	private boolean bleedMarginDeclared;

	private boolean bleedMarginCoverDeclared;

	private Map<Integer, Integer> spineWidths = new HashMap<Integer, Integer>();
	
	@Override
	public String getName() {
		return name;
	}

	@Override
	public int getSafetyMargin() {
		return safetyMargin;
	}

	@Override
	public int getBleedMargin() {
		return bleedMargin;
	}


	@Override
	public int getNormalPageHorizontalClamp() {
		return normalPageHorizontalClamp;
	}

	@Override
	public int getUsableWidth() {
		return usableWidth;
	}

	@Override
	public int getUsableHeight() {
		return usableHeight;
	}
	
	@Override
	public int getBleedMarginCover() {
		return bleedMarginCover;
	}

	@Override
	public int getCoverExtraVertical() {
		return coverExtraVertical;
	}

	@Override
	public int getCoverExtraHorizontal() {
		return getDeclaredCoverExtraHorizontal().orElse(0);
	}
	
	@Override
	public int getSpineWidth(int normalPageCount) {
		return getDeclaredSpineWidth(normalPageCount).orElse(0);
	}

	@Override
	public String getBinding() {
		return binding;
	}

	@Override
	public String getPageBinding() {
		return pageBinding;
	}

	@Override
	public boolean hasUnshadedPhotoPaperSurrounding() {
		return unshadedPhotoPaperSurrounding;
	}

	@Override
	public OptionalInt getDeclaredCoverExtraHorizontal() {
		return coverExtraHorizontal == null ? OptionalInt.empty() : OptionalInt.of(coverExtraHorizontal);
	}

	@Override
	public OptionalInt getDeclaredSpineWidth(int normalPageCount) {
		Integer width = spineWidths.get(normalPageCount);
		return width == null ? OptionalInt.empty() : OptionalInt.of(width);
	}

	@Override
	public String getProductClass() {
		return productClass;
	}

	@Override
	public List<Integer> getProductionNumbering() {
		return productionNumbering;
	}

	public void setProductClass(String productClass) {
		this.productClass = productClass == null ? null : productClass.trim();
	}

	/** Reads <code>productionnumbering</code>, e.g. "2,1"; an invalid list is ignored. */
	public void setProductionNumbering(String numbering) {
		List<Integer> result = new ArrayList<Integer>();
		if (numbering != null) {
			for (String part : numbering.trim().split("\\s*,\\s*")) {
				if (part.isEmpty()) {
					continue;
				}
				try {
					result.add(Integer.parseInt(part));
				} catch (NumberFormatException e) {
					return;
				}
			}
		}
		productionNumbering = Collections.unmodifiableList(result);
	}

	public void setName(String name) {
		this.name = name;
	}

	public void setSafetyMargin(int safetyMargin) {
		this.safetyMargin = safetyMargin;
	}

	public void setBleedMargin(int bleedMargin) {
		this.bleedMargin = bleedMargin;
		this.bleedMarginDeclared = true;
	}

	public void setNormalPageHorizontalClamp(int normalPageHorizontalClamp) {
		this.normalPageHorizontalClamp = normalPageHorizontalClamp;
	}

	public void setUsableWidth(int usableWidth) {
		this.usableWidth = usableWidth;
	}

	public void setUsableHeight(int usableHeight) {
		this.usableHeight = usableHeight;
	}

	public void setBleedMarginCover(int bleedMarginCover) {
		this.bleedMarginCover = bleedMarginCover;
		this.bleedMarginCoverDeclared = true;
	}

	public void setCoverExtraVertical(int coverExtraVertical) {
		this.coverExtraVertical = coverExtraVertical;
	}

	public void setCoverExtraHorizontal(int coverExtraHorizontal) {
		this.coverExtraHorizontal = coverExtraHorizontal;
	}

	public void setBinding(String binding) {
		this.binding = binding.trim();
	}

	public void setPageBinding(String pageBinding) {
		this.pageBinding = pageBinding.trim();
	}

	public void readSurrounding(String type, String pageTypes, String bindingShade) {
		if (pageTypes != null && Arrays.asList(pageTypes.trim().split("\\s*,\\s*")).contains("NormalPage")) {
			unshadedPhotoPaperSurrounding = "photopaperbook".equals(type)
					&& (bindingShade == null || "false".equalsIgnoreCase(bindingShade.trim()));
		}
	}
	
	public void addSpine(int pageCount, int width) {
		spineWidths.put(pageCount, width);
	}

	public void addSpine(String pageCount, String width) {
		if (pageCount != null && width != null) {
			try {
				addSpine(Integer.parseInt(pageCount.trim()), Integer.parseInt(width.trim()));
			} catch (NumberFormatException e) {
				// An incomplete spine entry supplies no width.
			}
		}
	}

	void fillBindingMetadataFrom(McfAlbumTypeImpl legacy) {
		if (conflict(binding, legacy.binding) || conflict(pageBinding, legacy.pageBinding)) {
			return;
		}
		if (binding == null || binding.isEmpty()) {
			binding = legacy.binding;
		}
		if (pageBinding == null || pageBinding.isEmpty()) {
			pageBinding = legacy.pageBinding;
		}
		if (coverExtraHorizontal == null) {
			coverExtraHorizontal = legacy.coverExtraHorizontal;
		}
		legacy.spineWidths.forEach(spineWidths::putIfAbsent);
		if (productClass == null || productClass.isEmpty()) {
			productClass = legacy.productClass;
		}
		if (productionNumbering.isEmpty()) {
			productionNumbering = legacy.productionNumbering;
		}
		if (!bleedMarginDeclared && legacy.bleedMarginDeclared) {
			bleedMargin = legacy.bleedMargin;
			bleedMarginDeclared = true;
		}
		if (!bleedMarginCoverDeclared && legacy.bleedMarginCoverDeclared) {
			bleedMarginCover = legacy.bleedMarginCover;
			bleedMarginCoverDeclared = true;
		}
	}

	private static boolean conflict(String active, String legacy) {
		return active != null && !active.isEmpty() && legacy != null && !legacy.isEmpty()
				&& !active.equalsIgnoreCase(legacy);
	}
	
}
