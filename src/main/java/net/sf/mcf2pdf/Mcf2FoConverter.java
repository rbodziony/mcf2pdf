/*******************************************************************************
 * ${licenseText}
 *******************************************************************************/
package net.sf.mcf2pdf;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.FilenameFilter;
import java.io.IOException;
import java.io.OutputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.Vector;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;

import net.sf.mcf2pdf.mcfelements.McfArea;
import net.sf.mcf2pdf.mcfelements.McfBackground;
import net.sf.mcf2pdf.mcfelements.McfBundlesize;
import net.sf.mcf2pdf.mcfelements.McfCalendarArea;
import net.sf.mcf2pdf.mcfelements.McfCalendarEvent;
import net.sf.mcf2pdf.mcfelements.impl.McfSvgCalendarImpl;
import net.sf.mcf2pdf.pagebuild.PageLegacyCalendar;
import net.sf.mcf2pdf.mcfelements.McfClipart;
import net.sf.mcf2pdf.mcfelements.McfFotobook;
import net.sf.mcf2pdf.mcfelements.McfImage;
import net.sf.mcf2pdf.mcfelements.McfImageBackground;
import net.sf.mcf2pdf.mcfelements.McfPage;
import net.sf.mcf2pdf.mcfelements.McfText;
import net.sf.mcf2pdf.mcfelements.McfxProject;
import net.sf.mcf2pdf.mcfelements.FotobookBuilder;
import net.sf.mcf2pdf.mcfelements.util.XslFoDocumentBuilder;
import net.sf.mcf2pdf.calendar.CalendarResources;
import net.sf.mcf2pdf.calendar.LegacyCalendarStyle;
import net.sf.mcf2pdf.calendar.CalendarEventCatalogue;
import net.sf.mcf2pdf.calendar.CalendarDateModel;
import net.sf.mcf2pdf.mcfglobals.McfAlbumType;
import net.sf.mcf2pdf.mcfglobals.McfProductCatalogue;
import net.sf.mcf2pdf.mcfglobals.McfResourceScanner;
import net.sf.mcf2pdf.pagebuild.AreaZOrder;
import net.sf.mcf2pdf.pagebuild.BitmapPageBuilder;
import net.sf.mcf2pdf.pagebuild.PageBackground;
import net.sf.mcf2pdf.pagebuild.PageBinding;
import net.sf.mcf2pdf.pagebuild.PageCalendar;
import net.sf.mcf2pdf.pagebuild.PageBuilder;
import net.sf.mcf2pdf.pagebuild.PageClipart;
import net.sf.mcf2pdf.pagebuild.PageDrawable;
import net.sf.mcf2pdf.pagebuild.PageHalfClip;
import net.sf.mcf2pdf.pagebuild.PageImage;
import net.sf.mcf2pdf.pagebuild.PageImageBackground;
import net.sf.mcf2pdf.pagebuild.PageNum;
import net.sf.mcf2pdf.pagebuild.PageRenderContext;
import net.sf.mcf2pdf.pagebuild.PageSvgArea;
import net.sf.mcf2pdf.pagebuild.PageText;

import org.apache.commons.io.IOUtils;
import org.apache.commons.io.filefilter.FileFilterUtils;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.jdom.output.XMLOutputter;
import org.xml.sax.SAXException;

import com.sun.jna.Native;
import com.sun.jna.platform.win32.Shell32;
import com.sun.jna.platform.win32.ShlObj;
import com.sun.jna.platform.win32.WinDef;

/**
 * The core class to convert MCF files to XSL-FO data (which then can be used
 * to render page based documents, e.g. PDF files).
 */
public class Mcf2FoConverter {

	private final static Log log = LogFactory.getLog(Mcf2FoConverter.class);

	private final List<McfProductCatalogue> productCatalogues = new ArrayList<>();

	/** Products withdrawn by CEWE (<code>products/legacy</code>), used when no active definition exists. */
	private final List<McfProductCatalogue> legacyProductCatalogues = new ArrayList<>();

	private McfResourceScanner resources;

	private McfAlbumType albumType;

	private PageBuilder currentPage;

	private PageRenderContext context;

	/** Calendar being converted and the month of the sheet being built (<code>null</code> on the cover). */
	private McfFotobook calendarBook;

	private CalendarDateModel.CalendarMonth calendarDateMonth;

	private String calendarLanguage;
	private LegacyCalendarStyle legacyCalendarStyle = LegacyCalendarStyle.CEWE6;

	private File tempImageDir;

	private File calendarResourcesDirectory;
	private File calendarWritableResourcesDirectory;

	private CalendarResources calendarResources;

	/** A4 portrait width, in mm. */
	public static final float A4_WIDTH_MM = 210f;

	/** A4 portrait height, in mm. */
	public static final float A4_HEIGHT_MM = 297f;

	private boolean splitToA4;

	private boolean splitPages;

	private boolean splitCover;

	/**
	 * Creates a new converter object with given settings.
	 *
	 * @param mcfInstallDir The installation directory of the MCF Software.
	 * @param mcfTempDir The temporary directory of the MCF Software to use. This
	 * is normally <code>&lt;USER_HOME>/.mcf</code>.
	 * @param tempImageDir The temporary directory to use for storing image files
	 * (created by this converter object). This directory is created if it does not exist.
	 *
	 * @throws IOException If any I/O problem occurs when reading files in the
	 * installation directory, or the temporary directory could not be created.
	 *
	 * @throws SAXException If any of the XML files in the installation directory
	 * which are parsed have a format error.
	 */
	public Mcf2FoConverter(File mcfInstallDir, File mcfTempDir, File tempImageDir,File hpsDirPath) throws IOException, SAXException {
		this(mcfInstallDir, mcfTempDir, tempImageDir, hpsDirPath, Collections.<File>emptyList());
	}

	/** Additional resource directories fill gaps; installed resources take precedence. */
	public Mcf2FoConverter(File mcfInstallDir, File mcfTempDir, File tempImageDir, File hpsDirPath,
			List<File> extraResourceDirs) throws IOException, SAXException {
		this.tempImageDir = tempImageDir;

		// Legacy definitions supplement the products recognized by the active installation.
		File resourcesDir = new File(mcfInstallDir, "Resources");
		if (!resourcesDir.isDirectory()) {
			throw new IOException("MCF Resources Directory " + resourcesDir.getAbsolutePath() + " does not exist");
		}
		calendarResourcesDirectory = resourcesDir;
		legacyCalendarStyle = LegacyCalendarStyle.fromResources(resourcesDir);

		File productsDir = new File(resourcesDir, "products");
		productCatalogues.addAll(scanForProducts(productsDir, McfProductCatalogue.CatalogueVersion.V6));
		productCatalogues.addAll(scanForProducts(resourcesDir, McfProductCatalogue.CatalogueVersion.PRE_V6));
		legacyProductCatalogues.addAll(scanForProducts(new File(productsDir, "legacy"),
				McfProductCatalogue.CatalogueVersion.V6));
		for (McfProductCatalogue legacy : legacyProductCatalogues) {
			for (McfProductCatalogue active : productCatalogues) {
				active.fillBindingMetadataFrom(legacy);
			}
		}

		// search all resources
		// on Windows, also scan "<Common Application Data>/hps", if existing
		File hpsDir = null;
		if (hpsDirPath == null) {
			hpsDir = null;
			int[] installedVersion = net.sf.mcf2pdf.calendar.CeweInstallation.version(resourcesDir);
			String localAppData = System.getenv("LOCALAPPDATA");
			File localHpsDir = localAppData == null ? null : new File(new File(localAppData, "CEWE"), "hps");
			if (net.sf.mcf2pdf.calendar.CeweInstallation.usesLocalAppDataHps(installedVersion)
					&& localHpsDir != null && localHpsDir.isDirectory()) {
				hpsDir = localHpsDir;
			}
			else try {
				char[] pszPath = new char[WinDef.MAX_PATH];
				if (Shell32.INSTANCE.SHGetFolderPath(null, ShlObj.CSIDL_COMMON_APPDATA, null, ShlObj.SHGFP_TYPE_CURRENT, pszPath).intValue() == 0) {
					File f = new File(new File(Native.toString(pszPath)), "hps");
					if (f.isDirectory()) {
						hpsDir = f;
					}
				}
			} catch (Throwable t) {
				// OK, no Windows, obviously
				// try home directory
				File homeHpsDir = new File(new File(System.getProperty("user.home")), ".mcf/hps");
				if (homeHpsDir.isDirectory()) {
					hpsDir = homeHpsDir;
				}
			}
		} else {
			hpsDir = hpsDirPath;
		}
		List<File> scanDirs = new ArrayList<File>();
		for (File extra : extraResourceDirs) {
			if (!extra.isDirectory()) {
				throw new IOException("Additional resource directory does not exist: " + extra);
			}
			scanDirs.add(extra);
		}
		scanDirs.add(new File(mcfInstallDir, "Resources"));
		scanDirs.add(mcfTempDir);
		calendarWritableResourcesDirectory = net.sf.mcf2pdf.calendar.CeweInstallation.writableResources(
				resourcesDir, hpsDir);
		if (hpsDir != null) {
			scanDirs.add(hpsDir);
		}
		log.debug("Searching for MCF resources in " + scanDirs);
		resources = new McfResourceScanner(scanDirs);
		resources.scan();
	}

	/**
	 * Enables A4 output mode. Instead of emitting each double page 1:1 with the
	 * size defined in the MCF file, every double page is split into its left and
	 * right page, and each one is scaled to fit an A4 page. The cover (back,
	 * spine and front) is scaled to fit one A4 page. The A4 orientation follows
	 * the shape of the album page (landscape album pages give landscape A4).
	 *
	 * @param splitToA4 <code>true</code> to enable A4 output.
	 */
	public void setSplitToA4(boolean splitToA4) {
		this.splitToA4 = splitToA4;
	}

	/**
	 * Enables single page output. Every double page is split into its left and
	 * right page, and each one becomes a PDF page in the original album page
	 * size. The cover (back, spine and front) stays one page in its original
	 * size. Ignored for books if A4 output is enabled, which splits pages as well.
	 * Calendars are cut horizontally into top/bottom halves, including the cover.
	 *
	 * @param splitPages <code>true</code> to enable single page output.
	 */
	public void setSplitPages(boolean splitPages) {
		this.splitPages = splitPages;
	}

	/**
	 * Enables cover splitting. The cover is cut into back cover, spine and
	 * front cover. The front cover becomes the first page of the document, the
	 * back cover the last one, and the spine is skipped. The cover parts keep
	 * their original size, or are fitted onto A4 if A4 output is enabled.
	 *
	 * @param splitCover <code>true</code> to enable cover splitting.
	 */
	public void setSplitCover(boolean splitCover) {
		this.splitCover = splitCover;
	}

	/**
	 * Performs conversion of the given MCF input file to XSL-FO data.
	 *
	 * @param mcfFile MCF input file.
	 * @param xslFoOut Stream to write the XSL-FO data to.
	 * @param dpi Resolution, in dots per inch, to use for image rendering. The
	 * higher the value, the better the quality, but the more RAM is consumed.
	 * @param maxPageNo Renders only up to the given page number (e.g. for testing settings).
	 * A value of -1 indicates to render all pages.
	 *
	 * @throws IOException If any I/O related problem occurs, e.g. reading the
	 * input file or any referenced image files.
	 *
	 * @throws SAXException If any XML related problem occurs, e.g. the input file
	 * has an invalid format.
	 */
	public void convert(File mcfFile, OutputStream xslFoOut, int dpi, boolean binding, boolean pageNum, int maxPageNo, double sx) throws IOException, SAXException {
		convert(mcfFile, xslFoOut, dpi, binding, pageNum, maxPageNo, sx, null);
	}

	/**
	 * Performs conversion of the given MCF input file to XSL-FO data.
	 * Supports both .mcf files and native CEWE .mcfx databases.
	 *
	 * @param mcfFile MCF input file (.mcf) or database file (.mcfx).
	 * @param xslFoOut Stream to write the XSL-FO data to.
	 * @param dpi Resolution, in dots per inch, to use for image rendering. The
	 * higher the value, the better the quality, but the more RAM is consumed.
	 * @param maxPageNo Renders only up to the given page number (e.g. for testing settings).
	 * A value of -1 indicates to render all pages.
	 * @param dbFilename Optional MCF entry selection when a database contains
	 * more than one .mcf file.
	 *
	 * @throws IOException If any I/O related problem occurs, e.g. reading the
	 * input file or any referenced image files.
	 *
	 * @throws SAXException If any XML related problem occurs, e.g. the input file
	 * has an invalid format.
	 */
	public void convert(File mcfFile, OutputStream xslFoOut, int dpi, boolean binding, boolean pageNum, int maxPageNo, double sx, String dbFilename) throws IOException, SAXException {
		if (mcfFile.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".mcfx")) {
			try (McfxProject project = McfxProject.extract(mcfFile, dbFilename)) {
				convertMcf(project.getMcfFile(), xslFoOut, dpi, binding, pageNum, maxPageNo, sx);
			}
		} else {
			convertMcf(mcfFile, xslFoOut, dpi, binding, pageNum, maxPageNo, sx);
		}
	}

	private void convertMcf(File mcfFile, OutputStream xslFoOut, int dpi, boolean binding, boolean pageNum,
			int maxPageNo, double sx) throws IOException, SAXException {
		// build MCF DOM
		log.debug("Reading MCF file");
		McfFotobook book = new FotobookBuilder().readFotobook(mcfFile);

		// retrieve global information
		File baseDir = mcfFile.getParentFile().getAbsoluteFile();
		File imageDir = new File(baseDir, book.getImageDir());
		if (!imageDir.isDirectory()) {
			log.warn("Image directory '" + imageDir.getAbsolutePath() + "' (imagedir=\"" + book.getImageDir()
					+ "\" in the project) does not exist; images will only be found next to the project file");
		}

		albumType = getAlbumType(book.getProductName());
		// fallback workaround
		if (albumType == null && book.getProductName().contains("_")) {
			String fixedType = book.getProductName().substring(0, book.getProductName().indexOf("_"));
			albumType = getAlbumType(fixedType);
			if (albumType != null)
				log.warn("Album Type " + book.getProductName() + " not found, falling back to " + fixedType);
		}

		if (albumType == null)
			throw new IOException("No album type definition found for used print product '" + book.getProductName() + "'");

		// prepare page render context
		context = new PageRenderContext(dpi, sx, resources, albumType);

		String product = book.getProductName();
		if (product != null && product.startsWith("CAL")) {
			convertCalendar(book, xslFoOut, maxPageNo, imageDir);
			return;
		}
		if (albumType.isSinglePageProduct()) {
			convertSinglePages(book, xslFoOut, maxPageNo, imageDir);
			return;
		}

		// create XSL-FO document
		XslFoDocumentBuilder docBuilder = new XslFoDocumentBuilder();

		// setting page widths for master pages
		int coverPageWidthPX = -1;
		int coverPageHeightPX = -1;
		int pageWidthPX = -1;
		int pageHeightPX = -1;
		McfBundlesize coverSize = null;
		McfBundlesize spreadSize = null;
		
		for (McfPage p : book.getPages()) {
			if (McfPage.FULLCOVER.matcher(p.getType()).matches() && coverPageWidthPX == -1 && coverPageHeightPX == -1) {
				coverSize = p.getBundlesize();
				coverPageWidthPX = context.toPixel(coverSize.getWidth() / 10.0f);
				coverPageHeightPX = context.toPixel(coverSize.getHeight() / 10.0f);
			} else if (McfPage.CONTENT.matcher(p.getType()).matches()&& pageWidthPX == -1 && pageHeightPX == -1 ) {
				spreadSize = p.getBundlesize();
				pageWidthPX = context.toPixel(spreadSize.getWidth() / 10.0f);
				pageHeightPX = context.toPixel(spreadSize.getHeight() / 10.0f);
			}
			if (coverPageWidthPX != -1 && coverPageHeightPX != -1 && pageWidthPX != -1 && pageHeightPX != -1) {
				break;
			}
		}
		
		// setting master pages
		int a4ShortPX = context.toPixel(A4_WIDTH_MM);
		int a4LongPX = context.toPixel(A4_HEIGHT_MM);
		// in A4 mode, orientation follows the shape of a single album page / the cover
		boolean pageLandscape = pageWidthPX / 2 > pageHeightPX;
		boolean coverLandscape = coverPageWidthPX > coverPageHeightPX;
		int a4PageW = pageLandscape ? a4LongPX : a4ShortPX;
		int a4PageH = pageLandscape ? a4ShortPX : a4LongPX;
		int a4CoverW = coverLandscape ? a4LongPX : a4ShortPX;
		int a4CoverH = coverLandscape ? a4ShortPX : a4LongPX;
		boolean split = splitToA4 || splitPages;
		int singlePageW = pageWidthPX / 2;

		// cover split: back cover | spine | front cover
		CoverSplit coverSplit = null;
		int coverOutW = coverPageWidthPX;
		if (splitCover && coverPageWidthPX > 0) {
			coverSplit = computeCoverSplit(book, coverSize, spreadSize, coverPageWidthPX, coverPageHeightPX, singlePageW);
			coverOutW = coverSplit.outputWidth(coverPageWidthPX);
			a4CoverW = coverSplit.landscape() ? a4LongPX : a4ShortPX;
			a4CoverH = coverSplit.landscape() ? a4ShortPX : a4LongPX;
		}

		if (splitToA4) {
			docBuilder.addPageMaster("cover", a4CoverW, a4CoverH);
			docBuilder.addPageMaster("default", a4PageW, a4PageH);
		} else if (splitPages) {
			docBuilder.addPageMaster("cover", coverOutW, coverPageHeightPX);
			docBuilder.addPageMaster("default", singlePageW, pageHeightPX);
		} else {
			docBuilder.addPageMaster("cover", coverOutW, coverPageHeightPX);
			docBuilder.addPageMaster("default", pageWidthPX, pageHeightPX);
		}

		// prepare temporary folder
		log.debug("Preparing temporary working directory");
		tempImageDir.mkdirs();

		// look for cover
		McfPage leftCover = null;
		McfPage rightCover = null;
		for (McfPage p : book.getPages()) {
			if (McfPage.FULLCOVER.matcher(p.getType()).matches()) {
				if (leftCover == null)
					leftCover = p;
				else
					rightCover = p;
			}
		}

		BitmapPageBuilder coverBuilder = null;
		BufferedImage backCover = null;
		if (leftCover != null) {
			log.info("Rendering cover...");
			coverBuilder = new BitmapPageBuilder(coverPageWidthPX, coverPageHeightPX, context, tempImageDir);
			if (splitToA4) {
				coverBuilder.setOutputPage(a4CoverW, a4CoverH, false, true, true);
			}
			currentPage = coverBuilder;
			processDoublePage(leftCover, rightCover, imageDir, false, false,
					book, coverPageWidthPX, coverPageHeightPX);
			docBuilder.startFlow("cover");
			if (coverSplit != null) {
				// front cover first, back cover is added after the last page
				BufferedImage cover = coverBuilder.renderImage();
				backCover = cropCover(cover, 0, coverSplit.backEnd(), coverOutW);
				coverBuilder.addImage(docBuilder, cropCover(cover, coverSplit.frontStart(), cover.getWidth(), coverOutW));
			} else {
				coverBuilder.addToDocumentBuilder(docBuilder);
			}
			docBuilder.endFlow();
		}

		// collect pages
		List<McfPage> normalPages = new Vector<McfPage>();

		for (McfPage p : book.getPages()) {
			if (McfPage.CONTENT.matcher(p.getType()).matches() || McfPage.EMPTY.matcher(p.getType()).matches()) {
				if (maxPageNo < 0 || p.getPageNr() <= maxPageNo)
					normalPages.add(p);
				else
					break;
			}
		}
		if (normalPages.isEmpty()) {
			throw new IOException("No standard pages found for rendering. Perhaps unknown MCF format version?");
		}

		// now, process pages as a pair
		// CEWE shows ALB72 layflat spreads without a fold shadow. Its cover
		// still has a separate spine; this setting applies to the interior only.
		boolean unshadedLayflat = "ALB72".equals(albumType.getName()) && albumType.hasUnshadedPhotoPaperSurrounding();
		boolean drawBinding = binding && !split && !unshadedLayflat;
		docBuilder.startFlow("default");
		log.debug("Starting rendering of " + normalPages.size() + " pages");
		for (int i = 0; i < normalPages.size(); i += 2) {
			log.info("Rendering pages " + i + "+" + (i+1) + "...");
			McfPage left = normalPages.get(i);
			McfPage right = i + 1 < normalPages.size() ? normalPages.get(i + 1) : null;
			BitmapPageBuilder spread = new BitmapPageBuilder(pageWidthPX, pageHeightPX, context, tempImageDir);
			// binding shadow makes no sense on separate sheets
			if (splitToA4) {
				spread.setOutputPage(a4PageW, a4PageH, true, isPrintable(left), isPrintable(right));
			} else if (splitPages) {
				spread.setOutputPage(singlePageW, pageHeightPX, true, isPrintable(left), isPrintable(right));
			}
			currentPage = spread;
			processDoublePage(left, right, imageDir, drawBinding, pageNum, book, pageWidthPX, pageHeightPX);
			currentPage.addToDocumentBuilder(docBuilder);
		}

		docBuilder.endFlow();

		if (backCover != null) {
			docBuilder.startFlow("cover");
			coverBuilder.addImage(docBuilder, backCover);
			docBuilder.endFlow();
		}

		// create and write document
		log.debug("Creating XSL-FO data");
		new XMLOutputter().output(docBuilder.createDocument(), xslFoOut);
	}

	private void processDoublePage(McfPage leftPage, McfPage rightPage, File imageDir,
			boolean addBinding, boolean addPageNum, McfFotobook book,
			int pageWidth, int pageHeight) throws IOException {
		// handle backgrounds
		PageBackground bg = new PageBackground(
				leftPage == null ? Collections.<McfBackground>emptyList() : leftPage.getBackgrounds(),
				rightPage == null ? Collections.<McfBackground>emptyList() : rightPage.getBackgrounds());
		currentPage.addDrawable(bg);

		// handle "area" elements
		List<McfArea> areas = new Vector<McfArea>();
		if (leftPage != null)
			areas.addAll(leftPage.getAreas());
		if (rightPage != null)
			areas.addAll(rightPage.getAreas());

		// Next to a flyleaf only one half is printed. Areas of either record may
		// cross the fold; keep their printed part and leave the flyleaf clear.
		UnaryOperator<PageDrawable> printedHalf = UnaryOperator.identity();
		if (leftPage != null && rightPage != null && isPrintable(leftPage) != isPrintable(rightPage)) {
			boolean keepRight = isPrintable(rightPage);
			printedHalf = d -> new PageHalfClip(d, keepRight);
		}
		addAreaDrawables(areas, printedHalf);

		if (addPageNum) {
			currentPage.addDrawable(new PageNum(book, leftPage, "left", pageWidth, pageHeight));
			currentPage.addDrawable(new PageNum(book, rightPage, "right", pageWidth, pageHeight));
		}

		if (addBinding) {
			currentPage.addDrawable(new PageBinding(resources.getBinding()));
		}
	}

	private void addAreaDrawables(List<? extends McfArea> areas) {
		addAreaDrawables(areas, UnaryOperator.identity());
	}

	private void addAreaDrawables(List<? extends McfArea> areas, UnaryOperator<PageDrawable> clip) {
		// paint in the order the CEWE editor establishes when loading the project
		java.util.Map<McfArea, Integer> zOrder = AreaZOrder.normalize(areas);
		for (McfArea a : areas) {
			int z = zOrder.get(a);
			UnaryOperator<PageDrawable> wrap = d -> AreaZOrder.withZPosition(clip.apply(d), z);
			if (McfArea.IMAGEBACKGROUNDAREA.matcher(a.getAreaType()).matches()) {
				currentPage.addDrawable(wrap.apply(new PageImageBackground((McfImageBackground)a.getContent(), calendarBook != null)));
			}
			else if (McfArea.IMAGEAREA.matcher(a.getAreaType()).matches()) {
				currentPage.addDrawable(wrap.apply(new PageImage((McfImage)a.getContent())));
			}
			else if (McfArea.CLIPARTAREA.matcher(a.getAreaType()).matches()) {
				currentPage.addDrawable(wrap.apply(new PageClipart((McfClipart)a.getContent())));
			}
			else if (McfArea.TEXTAREA.matcher(a.getAreaType()).matches()) {
				currentPage.addDrawable(wrap.apply(new PageText((McfText)a.getContent())));
			}
			else if (McfArea.SPINETEXTAREA.matcher(a.getAreaType()).matches()) {
				currentPage.addDrawable(wrap.apply(new PageText((McfText)a.getContent())));
			}
			else if (calendarBook != null && a.getContent() instanceof McfSvgCalendarImpl) {
				currentPage.addDrawable(wrap.apply(new PageLegacyCalendar(
						(McfSvgCalendarImpl) a.getContent(),
						PageCalendar.parse(calendarBook.getStartDateCalendarium()), calendarDateMonth, calendarLanguage,
						legacyCalendarStyle)));
			}
			else if (calendarBook == null && albumType.isSinglePageProduct()
					&& a.getContent() instanceof McfSvgCalendarImpl svg) {
				if (PageSvgArea.hasSource(svg)) {
					currentPage.addDrawable(wrap.apply(new PageSvgArea(svg)));
				} else {
					log.warn("SVG area on page " + a.getPage().getPageNr() + " has neither an SVG document nor a file; skipped");
				}
			}
			else if (calendarBook != null && "calendariumarea".equalsIgnoreCase(a.getAreaType())
					&& a.getContent() instanceof McfCalendarArea) {
				McfCalendarArea calendarArea = (McfCalendarArea)a.getContent();
				PageCalendar calendar = PageCalendar.createFromDateModel(calendarBook.getStartDateCalendarium(),
						calendarLanguage, a, calendarArea, calendarDateMonth,
						calendarResources.getLayouts(), calendarResources.getColors(),
						calendarBook.getCalendarColorSchemas());
				if (calendar != null) {
					currentPage.addDrawable(wrap.apply(calendar));
				}
				else if (calendarDateMonth != null
						&& !PageCalendar.isLayoutSupported(calendarArea.getLayoutSchema())) {
					log.warn("Calendar layout schema '" + calendarArea.getLayoutSchema() + "' is not rendered yet");
				}
			}
		}
	}

	/**
	 * Converts a wall calendar (CAL8). Every sheet is a vertical double page: the first
	 * page record is the top half and the second the bottom half of one page of the
	 * output. The areas of both records use the coordinates of the whole sheet.
	 * Titles and supported day tables are rendered from the CEWE catalogues.
	 */
	private void convertCalendar(McfFotobook book, OutputStream xslFoOut, int maxPageNo, File imageDir) throws IOException {
		if (!"CAL8".equals(book.getProductName())) {
			throw new IOException("Calendar product '" + book.getProductName() + "' is not supported, only CAL8");
		}
		if (splitToA4 || splitCover) {
			log.warn("The options for A4 output and cover splitting are ignored for calendars; use -1 to split sheets horizontally");
		}

		McfPage coverBack = null;
		McfPage coverFront = null;
		boolean legacySvg = false;
		List<McfPage> normalPages = new Vector<McfPage>();
		for (McfPage p : book.getPages()) {
			for (McfArea a : p.getAreas()) {
				legacySvg |= a.getContent() instanceof McfSvgCalendarImpl;
				if ("svgarea".equalsIgnoreCase(a.getAreaType())
						&& !(a.getContent() instanceof McfSvgCalendarImpl)) {
					throw new IOException("SVG calendar areas must contain an SVG document or template reference");
				}
			}
			Matcher cover = McfPage.CALENDAR_COVER.matcher(p.getType());
			if (cover.matches()) {
				if ("back".equals(cover.group(1))) {
					coverBack = p;
				} else {
					coverFront = p;
				}
			}
			else if (McfPage.CONTENT.matcher(p.getType()).matches()) {
				if (maxPageNo < 0 || p.getPageNr() <= maxPageNo) {
					normalPages.add(p);
				}
			}
		}
		if (normalPages.isEmpty() && coverBack == null) {
			throw new IOException("No calendar pages found for rendering");
		}
		calendarResources = CalendarResources.load(calendarResourcesDirectory, calendarWritableResourcesDirectory,
				book.getHolidaysLanguage(), book.getHolidaysCountry(), imageDir);
		log.info("Calendar entries: " + calendarResources.getHolidayFile());
		calendarLanguage = book.getHolidaysLanguage();
		if (calendarLanguage == null || calendarLanguage.trim().isEmpty()) {
			calendarLanguage = calendarResources.getHolidayLanguage();
		}
		if (calendarLanguage == null || calendarLanguage.trim().isEmpty()) {
			throw new IOException("Calendar language cannot be determined: the project has no holidays language"
					+ " and the CEWE calendar entries do not name one");
		}
		warnForUnknownCalendarCatalogEntries(book);

		McfBundlesize size = book.getPages().get(0).getBundlesize();
		int widthPX = context.toPixel(size.getWidth() / 10.0f);
		int heightPX = context.toPixel(size.getHeight() / 10.0f);

		XslFoDocumentBuilder docBuilder = new XslFoDocumentBuilder();
		docBuilder.addPageMaster("default", widthPX, splitPages ? heightPX - heightPX / 2 : heightPX);
		tempImageDir.mkdirs();
		docBuilder.startFlow("default");

		LocalDate firstMonth = PageCalendar.parse(book.getStartDateCalendarium());
		if (firstMonth == null) throw new IOException("Invalid calendar start date: " + book.getStartDateCalendarium());
		List<? extends McfCalendarEvent> events = calendarEvents(book, legacySvg);
		CalendarDateModel dateModel = firstMonth == null ? null
				: new CalendarDateModel(firstMonth, calendarLanguage, book.getHolidaysProvince(),
						calendarResources.getHolidays(), events, calendarHolidaysEnabled(book));
		if (dateModel != null) {
			for (String id : dateModel.getUnsupportedHolidayIds()) {
				log.warn("Unknown CEWE calendar holiday id '" + id + "'");
			}
		}
		calendarBook = book;
		if (coverBack != null || coverFront != null) {
			log.info("Rendering cover...");
			addCalendarSheet(docBuilder, widthPX, heightPX, coverBack, coverFront, null);
		}
		for (int i = 0; i < normalPages.size(); i += 2) {
			log.info("Rendering calendar sheet " + (i / 2 + 1) + "...");
			CalendarDateModel.CalendarMonth month = dateModel == null ? null : dateModel.getMonth(i / 2);
			addCalendarSheet(docBuilder, widthPX, heightPX, normalPages.get(i),
					i + 1 < normalPages.size() ? normalPages.get(i + 1) : null, month);
		}

		docBuilder.endFlow();
		new XMLOutputter().output(docBuilder.createDocument(), xslFoOut);
	}

	/**
	 * Converts a product whose page records are printed separately (folded cards,
	 * playing cards): every record becomes one PDF page of its own size, without
	 * spreads or binding. Records stored with a rotation (single-sided folded cards)
	 * are turned upright, as the CEWE editor shows them, and emitted in production order.
	 */
	private void convertSinglePages(McfFotobook book, OutputStream xslFoOut, int maxPageNo, File imageDir)
			throws IOException {
		if (splitToA4 || splitPages || splitCover) {
			log.warn("The options for A4 output, single pages and cover splitting are ignored for "
					+ albumType.getProductClass() + " products; every page is already a separate PDF page");
		}
		List<McfPage> pages = new ArrayList<McfPage>();
		for (McfPage p : book.getPages()) {
			if (McfPage.CONTENT.matcher(p.getType()).matches()) {
				pages.add(p);
			}
		}
		pages = productionOrder(pages, albumType.getProductionNumbering());
		if (maxPageNo >= 0) {
			pages = pages.subList(0, Math.min(maxPageNo, pages.size()));
		}
		if (pages.isEmpty()) {
			throw new IOException("No pages found for rendering");
		}

		XslFoDocumentBuilder docBuilder = new XslFoDocumentBuilder();
		Set<String> masters = new HashSet<String>();
		List<String> pageMasters = new ArrayList<String>();
		for (McfPage p : pages) {
			int widthPX = context.toPixel(p.getBundlesize().getWidth() / 10.0f);
			int heightPX = context.toPixel(p.getBundlesize().getHeight() / 10.0f);
			boolean sideways = quarterTurns(p.getRotation()) % 2 == 1;
			String master = sideways ? "page" + heightPX + "x" + widthPX : "page" + widthPX + "x" + heightPX;
			if (masters.add(master)) {
				docBuilder.addPageMaster(master, sideways ? heightPX : widthPX, sideways ? widthPX : heightPX);
			}
			pageMasters.add(master);
		}
		tempImageDir.mkdirs();
		warnForSvgDesignTemplates(pages);

		for (int i = 0; i < pages.size(); i++) {
			McfPage p = pages.get(i);
			log.info("Rendering page " + p.getPageNr() + " (" + (i + 1) + " of " + pages.size() + ")...");
			int widthPX = context.toPixel(p.getBundlesize().getWidth() / 10.0f);
			int heightPX = context.toPixel(p.getBundlesize().getHeight() / 10.0f);
			BitmapPageBuilder page = new BitmapPageBuilder(widthPX, heightPX, context, tempImageDir);
			currentPage = page;
			page.addDrawable(PageBackground.single(p.getBackgrounds()));
			addAreaDrawables(p.getAreas());
			BufferedImage image = PageBackground.rotateQuarterTurns(page.renderImage(), p.getRotation());
			docBuilder.startFlow(pageMasters.get(i));
			page.addImage(docBuilder, image);
			docBuilder.endFlow();
		}
		new XMLOutputter().output(docBuilder.createDocument(), xslFoOut);
	}

	/**
	 * Orders the records by <code>productionnumbering</code>, which gives the production
	 * position (1-based) of each record in project order. Without a complete numbering
	 * for these records the project order is kept.
	 */
	static List<McfPage> productionOrder(List<McfPage> pages, List<Integer> numbering) {
		if (numbering.size() != pages.size() || !new HashSet<Integer>(numbering).equals(
				java.util.stream.IntStream.rangeClosed(1, pages.size()).boxed().collect(java.util.stream.Collectors.toSet()))) {
			return pages;
		}
		McfPage[] ordered = new McfPage[pages.size()];
		for (int i = 0; i < pages.size(); i++) {
			ordered[numbering.get(i) - 1] = pages.get(i);
		}
		return Arrays.asList(ordered);
	}

	/**
	 * Card designs (<code>categories/SVGTemplates/...svg</code>) print a PDF that CEWE
	 * downloads with the design; the add-ons only contain low resolution previews with
	 * photo placeholders, so the design is left out and named in the log.
	 */
	private void warnForSvgDesignTemplates(List<McfPage> pages) {
		Set<String> reported = new HashSet<String>();
		for (McfPage p : pages) {
			for (McfBackground bg : p.getBackgrounds()) {
				String name = bg.getTemplateName();
				if (name != null && name.startsWith("categories/SVGTemplates/")) {
					String template = name.split(",", 2)[0];
					if (reported.add(template)) {
						log.warn("Design template " + template + " is not rendered; only its page content is exported");
					}
				}
			}
		}
	}

	private static int quarterTurns(int rotation) {
		return ((rotation % 360) + 360) % 360 / 90;
	}

	static boolean calendarHolidaysEnabled(McfFotobook book) {
		String features = book.getHolidaysFeatures();
		if (features != null) {
			return java.util.Arrays.asList(features.trim().split("\\s*,\\s*")).contains("holidays");
		}
		String legacy = book.getHolidaysShowHolidays();
		return legacy == null || !("0".equals(legacy.trim()) || "false".equalsIgnoreCase(legacy.trim()));
	}

	List<? extends McfCalendarEvent> calendarEvents(McfFotobook book,
			boolean legacySvg) throws IOException {
		if (legacySvg && ("0".equals(book.getHolidaysShowEvents())
				|| "false".equalsIgnoreCase(book.getHolidaysShowEvents()))) return Collections.emptyList();
		if (!legacySvg || !book.getCalendarEvents().isEmpty()) return book.getCalendarEvents();
		return CalendarEventCatalogue.load(resources.getCalendarEventsFile());
	}

	private void warnForUnknownCalendarCatalogEntries(McfFotobook book) {
		for (McfPage page : book.getPages()) {
			for (McfArea area : page.getAreas()) {
				if (!(area.getContent() instanceof McfCalendarArea)) {
					continue;
				}
				McfCalendarArea calendar = (McfCalendarArea) area.getContent();
				if (calendar.getLayoutSchema() != null
						&& calendarResources.getLayouts().getLayout(calendar.getLayoutSchema()) == null) {
					log.warn("Unknown calendar layout schema '" + calendar.getLayoutSchema() + "'");
				}
				if (calendar.getColorSchema() != null
						&& calendarResources.getColors().getSchema(calendar.getColorSchema(),
								book.getCalendarColorSchemas()) == null) {
					log.warn("Unknown calendar color schema '" + calendar.getColorSchema() + "'");
				}
			}
		}
	}

	private void addCalendarSheet(XslFoDocumentBuilder docBuilder, int widthPX, int heightPX,
			McfPage top, McfPage bottom, CalendarDateModel.CalendarMonth dateMonth) throws IOException {
		calendarDateMonth = dateMonth;
		BitmapPageBuilder sheet = new BitmapPageBuilder(widthPX, heightPX, context, tempImageDir);
		currentPage = sheet;
		currentPage.addDrawable(new PageBackground(
				top == null ? Collections.<McfBackground>emptyList() : top.getBackgrounds(),
				bottom == null ? Collections.<McfBackground>emptyList() : bottom.getBackgrounds(), true));
		List<McfArea> areas = new Vector<McfArea>();
		if (top != null)
			areas.addAll(top.getAreas());
		if (bottom != null)
			areas.addAll(bottom.getAreas());
		addAreaDrawables(areas);
		if (splitPages) {
			sheet.addHorizontalHalvesToDocumentBuilder(docBuilder);
		} else {
			sheet.addToDocumentBuilder(docBuilder);
		}
	}

	/** Cover wrap of most CEWE hardcover products (<code>coverextrahorizontal="40"</code>), in mm. */
	private static final float DEFAULT_COVER_WRAP_MM = 4f;

	private record CoverSplit(int backEnd, int frontStart, boolean landscape) {
		int outputWidth(int coverWidth) {
			return Math.max(backEnd, coverWidth - frontStart);
		}
	}

	private CoverSplit computeCoverSplit(McfFotobook book, McfBundlesize cover, McfBundlesize spread,
			int coverWidthPX, int coverHeightPX, int singlePageWidthPX) {
		if (spread != null && spread.getWidth() > 0) {
			OptionalInt wrap = albumType.getDeclaredCoverExtraHorizontal();
			int extraWidth = cover.getWidth() - spread.getWidth();
			if (wrap.isPresent() && wrap.getAsInt() >= 0) {
				int spine = extraWidth - 2 * wrap.getAsInt();
				if (spine >= 0 && spine <= cover.getWidth() / 3) {
					return coverSplitInMillimeters(cover, spine);
				}
			} else if (extraWidth >= 0) {
				int pageCount = (int) book.getPages().stream().filter(p -> McfPage.CONTENT.matcher(p.getType()).matches()).count();
				OptionalInt spine = albumType.getDeclaredSpineWidth(pageCount);
				boolean stapledWithoutExtraWidth = extraWidth == 0 && "stapled".equalsIgnoreCase(albumType.getPageBinding());
				if (spine.orElse(-1) == 0 || (spine.isEmpty() && stapledWithoutExtraWidth)) {
					return coverSplitInMillimeters(cover, 0);
				}
			}
		}
		int spinePX = estimateSpineWidthPX(book, coverWidthPX, singlePageWidthPX);
		int partWidth = (coverWidthPX - spinePX) / 2;
		return new CoverSplit(partWidth, coverWidthPX - partWidth, partWidth > coverHeightPX);
	}

	private CoverSplit coverSplitInMillimeters(McfBundlesize cover, int spineTenthsOfMillimeter) {
		float width = (cover.getWidth() - spineTenthsOfMillimeter) / 20.0f;
		float frontStart = (cover.getWidth() + spineTenthsOfMillimeter) / 20.0f;
		return new CoverSplit(context.toPixel(width), context.toPixel(frontStart),
				width > cover.getHeight() / 10.0f);
	}

	private static BufferedImage cropCover(BufferedImage cover, int start, int end, int outputWidth) {
		BufferedImage crop = cover.getSubimage(start, 0, end - start, cover.getHeight());
		if (crop.getWidth() == outputWidth) {
			return crop;
		}
		// Pixel rounding can make one crop a column shorter. Extend its outer edge,
		// preserving all source columns and leaving the fold edge at the crop boundary.
		BufferedImage padded = new BufferedImage(outputWidth, crop.getHeight(), BufferedImage.TYPE_INT_ARGB);
		boolean back = start == 0;
		int padding = outputWidth - crop.getWidth();
		int edge = back ? 0 : crop.getWidth() - 1;
		int paddingStart = back ? 0 : crop.getWidth();
		Graphics2D g = padded.createGraphics();
		g.drawImage(crop, back ? padding : 0, 0, null);
		g.drawImage(crop, paddingStart, 0, paddingStart + padding, crop.getHeight(),
				edge, 0, edge + 1, crop.getHeight(), null);
		g.dispose();
		return padded;
	}

	/**
	 * Computes the spine width of the cover. The cover consists of back cover,
	 * spine and front cover. Sources, in this order:
	 * <ol>
	 * <li>the cover wrap (<code>coverextrahorizontal</code>) of the album type:
	 * back and front cover are one album page plus the wrap each;</li>
	 * <li>the thickness of the rotated spine text area in the centre of the
	 * cover, which CEWE sizes to the spine (CEWE 6.1 used a normal text area
	 * rotated by 90 degrees; the spine logo area is smaller and not used);</li>
	 * <li>the usual CEWE cover wrap of 4 mm (newer product catalogues do not
	 * contain the wrap any more);</li>
	 * <li>otherwise everything between two album pages is treated as spine.</li>
	 * </ol>
	 */
	private int estimateSpineWidthPX(McfFotobook book, int coverWidthPX, int singlePageWidthPX) {
		int extraPX = context.toPixel(albumType.getCoverExtraHorizontal() / 10.0f);
		int spinePX = coverWidthPX - 2 * (singlePageWidthPX + extraPX);
		if (extraPX > 0 && isPlausibleSpine(spinePX, coverWidthPX)) {
			log.debug("Spine width from album type: " + spinePX + " px");
			return spinePX;
		}

		int fromAreas = 0;
		for (McfPage p : book.getPages()) {
			if (!McfPage.FULLCOVER.matcher(p.getType()).matches()) {
				continue;
			}
			for (McfArea a : p.getAreas()) {
				int rotation = Math.round(a.getRotation()) % 180;
				boolean textArea = a.getAreaType() != null
						&& (McfArea.SPINETEXTAREA.matcher(a.getAreaType()).matches()
								|| McfArea.TEXTAREA.matcher(a.getAreaType()).matches());
				if (!textArea || rotation != 90 && rotation != -90) {
					continue;
				}
				// rotated by 90 degrees around its centre: its height is the horizontal extent
				int centerPX = context.toPixel((a.getLeft() + a.getWidth() / 2) / 10.0f);
				int thicknessPX = context.toPixel(a.getHeight() / 10.0f);
				if (Math.abs(centerPX - coverWidthPX / 2) <= coverWidthPX / 100
						&& isPlausibleSpine(thicknessPX, coverWidthPX)) {
					fromAreas = Math.max(fromAreas, thicknessPX);
				}
			}
		}
		if (fromAreas > 0) {
			log.debug("Spine width from spine text area: " + fromAreas + " px");
			return fromAreas;
		}

		spinePX = coverWidthPX - 2 * (singlePageWidthPX + context.toPixel(DEFAULT_COVER_WRAP_MM));
		if (isPlausibleSpine(spinePX, coverWidthPX)) {
			log.info("Spine width not defined by the product; assuming the usual cover wrap of "
					+ DEFAULT_COVER_WRAP_MM + " mm, spine " + spinePX + " px");
			return spinePX;
		}

		spinePX = coverWidthPX - 2 * singlePageWidthPX;
		if (!isPlausibleSpine(spinePX, coverWidthPX)) {
			spinePX = 0;
		}
		log.warn("Spine width of the cover is unknown; assuming " + spinePX
				+ " px, cover parts may contain a part of the spine");
		return spinePX;
	}

	private static boolean isPlausibleSpine(int spinePX, int coverWidthPX) {
		return spinePX > 0 && spinePX <= coverWidthPX / 3;
	}

	private static boolean isPrintable(McfPage page) {
		return page != null && !McfPage.EMPTY.matcher(page.getType()).matches();
	}

	private McfAlbumType getAlbumType(String albumTypeName) throws IOException {
		for (McfProductCatalogue cat : productCatalogues) {
			McfAlbumType atype = cat.getAlbumType(albumTypeName);
			if (atype != null)
				return atype;
		}
		for (McfProductCatalogue cat : legacyProductCatalogues) {
			McfAlbumType atype = cat.getAlbumType(albumTypeName);
			if (atype != null) {
				log.info("Product " + albumTypeName + " is no longer offered by CEWE; using its definition from products/legacy");
				return atype;
			}
		}

		return null;
	}

	private List<McfProductCatalogue> scanForProducts(File productsDir, McfProductCatalogue.CatalogueVersion version) {
		List<McfProductCatalogue> catalogues = new ArrayList<>();
		File[] files = productsDir.listFiles((FilenameFilter)FileFilterUtils.suffixFileFilter(".xml"));
		if (files == null) {
			return catalogues;
		}
		Arrays.sort(files);
		for (File f : files) {
			// try to read, fail is ok!
			FileInputStream fis = null;
			try {
				log.debug("Checking XML file for product catalogue: " + f);
				fis = new FileInputStream(f);
				McfProductCatalogue cat = McfProductCatalogue.read(fis, version);
				if (cat != null && !cat.isEmpty()) {
					log.debug("Adding product catalogue found in " + f);
					catalogues.add(cat);
				}
			}
			catch (Exception e) {
			}
			finally {
				IOUtils.closeQuietly(fis);
			}
		}
		return catalogues;
	}

}
