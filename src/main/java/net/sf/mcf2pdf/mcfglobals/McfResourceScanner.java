/*******************************************************************************
 * ${licenseText}
 *******************************************************************************/
package net.sf.mcf2pdf.mcfglobals;

import java.awt.Font;
import java.awt.FontFormatException;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.digester3.Digester;
import org.apache.commons.io.IOUtils;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import net.sf.mcf2pdf.mcfconfig.Decoration;
import net.sf.mcf2pdf.mcfconfig.Fading;
import net.sf.mcf2pdf.mcfconfig.Template;
import net.sf.mcf2pdf.mcfelements.impl.DigesterConfiguratorImpl;

/**
 * "Dirty little helper" which scans installation directory and temporary
 * directory of fotobook software for background images, cliparts, fonts,
 * and masks (fadings). As there is no (known) usable TOC for these, we just
 * take what we find.
 */
public class McfResourceScanner {
	
	private final static Log log = LogFactory.getLog(McfResourceScanner.class);

	private List<File> scanDirs = new ArrayList<File>();

	private Map<String, File> foundImages = new HashMap<String, File>();

	private Map<String, File> foundClips = new HashMap<String, File>();

	private Map<String, Font> foundFonts = new HashMap<String, Font>();

	private Map<String, Font> foundFontsByPostScriptName = new HashMap<String, Font>();
	
	private Map<String, File> foundColors = new HashMap<String, File>();

	private Map<String, Fading> foundDecorations = new HashMap<String, Fading>();

	private Map<String, File> foundedDesignelementIDs = new HashMap<String, File>();

	private Map<String, Boolean> multicolorBackgrounds = new HashMap<String, Boolean>();

	private Map<String, String> multicolorSources = new HashMap<String, String>();

	private static final Pattern IMAGE_VARIANT = Pattern.compile("(\\d+)-\\d+-\\d+");

	private static final Pattern TEMPLATE_TAG = Pattern.compile("<template\\s[^>]*>");
	private File foundBinding;

	public McfResourceScanner(List<File> scanDirs) {
		this.scanDirs.addAll(scanDirs);
	}

	public void scan() throws IOException {
		for (File f : scanDirs) {
			scanDirectory(f);
		}
		log.debug("finished scanning ");
	}

	/** Resolve an exact CEWE-relative path; later roots retain installation precedence. */
	public File getCalendarResource(String relativePath) throws IOException {
		if (relativePath == null || relativePath.trim().isEmpty()) return null;
		String path = relativePath.replace('\\', '/');
		if (!path.startsWith("categories/SVGCalendars/") || path.contains("..") || path.contains(":")) {
			throw new IOException("Invalid calendar resource path: " + relativePath);
		}
		for (int i = scanDirs.size() - 1; i >= 0; i--) {
			for (String prefix : new String[] { "", "photofun/", "Resources/photofun/" }) {
				File candidate = new File(scanDirs.get(i), prefix + path);
				if (candidate.isFile()) return candidate;
			}
		}
		return null;
	}

	/**
	 * Resolves an SVG file of a playing card area (<code>SVG_IMAGE fileName</code>), which
	 * CEWE stores relative to <code>photofun/SVGPlayingCards</code>.
	 */
	public File getPlayingCardResource(String relativePath) throws IOException {
		if (relativePath == null || relativePath.trim().isEmpty()) return null;
		String path = relativePath.replace('\\', '/');
		if (path.startsWith("/") || path.contains("..") || path.contains(":")) {
			throw new IOException("Invalid playing card resource path: " + relativePath);
		}
		for (int i = scanDirs.size() - 1; i >= 0; i--) {
			for (String prefix : new String[] { "SVGPlayingCards/", "photofun/SVGPlayingCards/",
					"Resources/photofun/SVGPlayingCards/" }) {
				File candidate = new File(scanDirs.get(i), prefix + path);
				if (candidate.isFile()) return candidate;
			}
		}
		return null;
	}

	public File getCalendarEventsFile() {
		for (int i = scanDirs.size() - 1; i >= 0; i--) {
			File file = new File(scanDirs.get(i), "calendarEvents.xml");
			if (file.isFile()) return file;
		}
		return null;
	}

	private void scanDirectory(File dir) throws IOException {
		if (!dir.isDirectory())
			return;

		for (File f : dir.listFiles()) {
			log.debug("checking "+f.getAbsolutePath());
			if (f.isDirectory())
				scanDirectory(f);
			else {
				String nm = f.getName().toLowerCase(Locale.US);
				log.debug("nm="+nm);
				String path = f.getAbsolutePath();
				log.debug("nm="+nm);
				log.debug("path="+path);
				if (nm.matches(".+\\.(jp(e?)g|webp|bmp)")) {
					String id = nm.substring(0, nm.indexOf("."));
					registerImage(id, f);
					Matcher variant = IMAGE_VARIANT.matcher(id);
					if (variant.matches()) {
						registerImage(variant.group(1), f);
					}
				}
				else if (nm.matches(".+\\.(clp|svg)")) {
					String id = f.getName().substring(0, nm.lastIndexOf("."));
					foundClips.put(id, f);
				}
				else if (nm.equals("1_color_backgrounds.xml")) {
					log.debug("Processing 1-color backgrounds " + f.getAbsolutePath());
					List<Template> colors = loadColorsMapping(f);
					for (Template color : colors) {
						File colorFile = new File(f.getParent() + '/' + color.getFilename());
						foundColors.put(color.getName(), colorFile);
					}
				}
				else if (nm.equals("backgrounds_default.xml")) {
					log.debug("Processing default backgrounds " + f.getAbsolutePath());
					loadBackgroundTemplates(f);
					List<Template> colors = loadColorsMapping(f);
					for (Template color : colors) {
						File colorFile = new File(f.getParent() + '/' + color.getFilename());
						foundColors.put(color.getName(), colorFile);
					}
				}
				else if (nm.equals("multicolor-2012.xml")) {
					log.debug("Processing multicolor-2012 backgrounds " + f.getAbsolutePath());
					List<Template> colors = loadColorsMapping(f);
					for (Template color : colors) {
						File colorFile = new File(f.getParent() + '/' + color.getFilename());
						foundColors.put(color.getName(), colorFile);
					}
				}
				else if (nm.equals("multicolor-bg.xml")) {
					log.debug("Processing multicolor-bg " + f.getAbsolutePath());
					List<Template> colors = loadColorsMapping(f);
					for (Template color : colors) {
						File colorFile = new File(f.getParent() + '/' + color.getFilename());
						foundColors.put(color.getName(), colorFile);
					}
				}
				else if(nm.matches(".+\\.ttf")) {
					Font font = loadFont(f);
					foundFonts.put(font.getFamily(), font);
					foundFontsByPostScriptName.put(font.getPSName(), font);
				}
				else if(nm.matches("normalbinding.*\\.png")) {
					foundBinding = f;
				}
				else if (nm.endsWith(".xml") && path.replace('\\', '/').toLowerCase(Locale.US).contains("/backgrounds/")) {
					loadBackgroundTemplates(f);
				}
				else if (nm.matches(".+\\.xml") && path.contains("decorations")) {
					log.debug("in last if checking "+f.getName());
					String id = f.getName().substring(0, nm.lastIndexOf("."));
					List<Decoration> spec = loadDecoration(f);
					if (spec.size() == 1) {
						String type = spec.get(0).getType();

						String designElementId = spec.get(0).getDesignElementId();
						if (designElementId != null) {
							foundDecorations.put(spec.get(0).getDesignElementId(), spec.get(0).getFading());
							// old MCF files reference frames by name, e.g. 6222-DECO-CC
							registerDecorationName(spec.get(0));
						}
						else {
							if(type.equalsIgnoreCase("fading")) {
								String fadingdesignElementId = spec.get(0).getFading().getDesignElementId();
								if (fadingdesignElementId != null) {
									Fading temp = new Fading();
									temp.setFile(spec.get(0).getFading().getFile());
									foundDecorations.put(fadingdesignElementId, temp);
								}
								continue;
							}
							if(type.equalsIgnoreCase("clipart")) {
								// clipboard
								String clipartdesignElementId = spec.get(0).getClipart().getDesignElementId();
								if (clipartdesignElementId != null) {
									Fading temp = new Fading();
									temp.setClipart(spec.get(0).getClipart());
									foundDecorations.put(clipartdesignElementId, temp);
								}
								continue;
							}
						}
						continue;
					}
					if(spec.size() >1) {
						log.info("Processing decorations from: " + path);
						for(Decoration dec:spec) {
							String type = dec.getType();
							// fading
							if(type.equalsIgnoreCase("fading")) {
								String designElementId = dec.getFading().getDesignElementId();
								if (designElementId != null) {
									Fading temp = new Fading();
									temp.setFile(dec.getFading().getFile());
									foundDecorations.put(designElementId, temp);
								}
								continue;
							}
							if(type.equalsIgnoreCase("clipart")) {
									// clipboard
									String designElementId = dec.getClipart().getDesignElementId();
									if (designElementId != null) {
										Fading temp = new Fading();
										temp.setClipart(dec.getClipart());
										foundDecorations.put(designElementId, temp);
									}
									continue;
							}
						}
					} else {
						log.warn("Failed to load decorations from: " + path);
						//if(id.equalsIgnoreCase("cliparts_default") ||
						//		id.equalsIgnoreCase("masks_default")) {
							for (Decoration d : spec
							) {
								if(d.getClipart() != null)
								 	foundedDesignelementIDs.put(d.getClipart().getDesignElementId(), new File(dir.getAbsolutePath() + File.separatorChar +d.getClipart().getFile().replace("svg","clp")));
                                if(d.getFading() != null)
                                	foundedDesignelementIDs.put(d.getFading().getDesignElementId(),new File(dir.getAbsolutePath()+File.separatorChar+d.getFading().getFile()));
							}
							log.debug("founded " + spec.size() + " design elements ID's");
						//}
					}
				}
			}
		}
		log.debug("finished scanning ");
	}

	private void registerImage(String id, File f) {
		File current = foundImages.get(id);
		if (current == null || imageRank(f.getAbsolutePath()) >= imageRank(current.getAbsolutePath())) {
			foundImages.put(id, f);
		}
	}

	/** Reads <code>multicolor</code> and <code>multicolor_id</code> of background templates; a single multicolor definition wins. */
	private void loadBackgroundTemplates(File f) {
		String xml;
		try {
			xml = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
		} catch (IOException e) {
			log.warn("Cannot read background templates from " + f.getAbsolutePath(), e);
			return;
		}
		Matcher template = TEMPLATE_TAG.matcher(xml);
		while (template.find()) {
			String tag = template.group();
			String type = attribute(tag, "designElementType");
			String name = attribute(tag, "name");
			if (name == null || type == null || !type.startsWith("background")) {
				continue;
			}
			boolean multicolor = "1".equals(attribute(tag, "multicolor"));
			String multicolorId = attribute(tag, "multicolor_id");
			Boolean known = multicolorBackgrounds.get(name);
			multicolorBackgrounds.put(name, multicolor || Boolean.TRUE.equals(known));
			if (multicolorId != null) {
				multicolorSources.putIfAbsent(name, multicolorId);
			}
		}
	}

	private static String attribute(String tag, String name) {
		Matcher m = Pattern.compile("\\s" + name + "=\"([^\"]*)\"").matcher(tag);
		return m.find() ? m.group(1) : null;
	}

	/** Thumbnails and refinement masks share the id of the design element but are not the background itself. */
	static boolean isPreviewOrMask(String path) {
		return imageRank(path) < 2;
	}

	static int imageRank(String path) {
		String p = path.replace('\\', '/').toLowerCase(Locale.US);
		if (p.contains("/spotcolor/") || p.contains("/refinement/")) return 0;
		if (p.contains("/thumbnails/")) return 1;
		return 2;
	}

	private void registerDecorationName(Decoration decoration) {
		if (decoration.getId() != null && decoration.getFading() != null) {
			foundDecorations.putIfAbsent(decoration.getId(), decoration.getFading());
		}
	}

	private static Font loadFont(File f) throws IOException {
		FileInputStream is = new FileInputStream(f);
		try {
			return Font.createFont(Font.TRUETYPE_FONT, is);
		} catch (FontFormatException e) {
			throw new IOException(e);
		}
		finally {
			IOUtils.closeQuietly(is);
		}
	}

	private static List<Template> loadColorsMapping(File f) {
		Digester digester = new Digester();
		DigesterConfiguratorImpl configurator = new DigesterConfiguratorImpl();
		try {
			configurator.configureDigester(digester, f);
			return digester.parse(f);
		} catch (Exception e) {
			log.warn("Cannot parse 1-color file", e);
		}
		return Collections.emptyList();
	}
	
	private static List<Decoration> loadDecoration(File f) {
		Digester digester = new Digester();
		log.debug("in load decorations with " + f.getAbsolutePath());
		DigesterConfiguratorImpl configurator = new DigesterConfiguratorImpl();
		try {
			configurator.configureDigester(digester, f);
			log.debug("trying parsing file " +f.getName());
			return digester.parse(f);
		} catch (Exception e) {
			log.warn("Failed to load decorations", e);
		}
		return null;
	}


	public File getImage(String id) {
		return foundImages.get(id);
	}
	
	/** @return whether a background template is multicolor, or <code>null</code> if no template is known */
	public Boolean isMulticolorBackground(String id) {
		return multicolorBackgrounds.get(id);
	}

	/** @return the id of the neutral image CEWE recolours for a multicolor background, or <code>null</code> */
	public String getMulticolorSourceId(String id) {
		return multicolorSources.get(id);
	}

	public File getColorImage(String name) {
		return foundColors.get(name);
	}

	public File getClip(String id) {
		return foundClips.get(id);
	}

	public File getBinding() {
		return foundBinding;
	}

	public Font getFont(String id) {
		return foundFonts.get(id);
	}

	public Font getFont(String family, boolean bold) {
		if ("FranklinGothic".equalsIgnoreCase(family)) {
			Font selected = foundFontsByPostScriptName.get(bold ? "FranklinGothic-Medium" : "FranklinGothic");
			if (selected != null) {
				return selected;
			}
			Font book = foundFontsByPostScriptName.get("FranklinGothic");
			if (book != null) {
				return bold ? book.deriveFont(Font.BOLD) : book;
			}
		}
		Font font = getFont(family);
		return font == null ? null : font.deriveFont(bold ? Font.BOLD : Font.PLAIN);
	}

	public Fading getDecoration(String id) {
		return foundDecorations.get(id);
	}

	public File getClipDesignedID(String designElementId) {
		return foundedDesignelementIDs.get(designElementId);
	}

	public String passePartoutDesignElementId(String passePartoutDesignElementId) {
		return foundedDesignelementIDs.get(passePartoutDesignElementId).getName();
	}
}
