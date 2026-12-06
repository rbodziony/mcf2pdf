/*******************************************************************************
 * ${licenseText}
 *******************************************************************************/
package net.sf.mcf2pdf.pagebuild;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.font.FontRenderContext;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextLayout;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.Writer;
import java.text.AttributedCharacterIterator;
import java.text.AttributedString;
import java.util.List;
import java.util.Vector;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.TextNode;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.select.Elements;

import net.sf.mcf2pdf.mcfelements.McfText;
import net.sf.mcf2pdf.mcfelements.util.ImageUtil;
import net.sf.mcf2pdf.pagebuild.FormattedTextParagraph.Alignment;


/**
 * TODO comment
 */
public class PageText implements PageDrawable {
	
	private final static Log log = LogFactory.getLog(PageText.class);

	private static final Pattern PATTERN_HTML_TEXT_PARA = Pattern.compile("<p\\s([^>]*)>((.(?!</p>))*.)</p>");
	private static final Pattern PATTERN_PARA_ALIGN = Pattern.compile("(?:\\s|^)align=\"([^\"]+)\"");
	private static final Pattern PATTERN_PARA_STYLE = Pattern.compile("(?:\\s|^)style=\"([^\"]+)\"");

	private static final Pattern PATTERN_HTML_TEXT_SPAN = Pattern.compile("<span\\s+style=\"([^\"]+)\"[^>]*>((.(?!</span>))*.)</span>");
	private static final Pattern PATTERN_BODY_STYLE = Pattern.compile("<body\\s([^>]*)style=\"([^\"]+)\">");
	private static final Pattern PATTERN_TABLE_STYLE = Pattern.compile("<table\\s([^>]*)style=\"([^\"]+)\">");
	private static final Pattern PATTERN_HTML_TEXT = Pattern.compile("([^<]\\w+[^/> ])");

	private static final String BR_TAG = "<br />";

	private static final Pattern DUPLICATE_STYLE = Pattern.compile("style=\"([^\"]*)\"\\s+style=\"([^\"]*)\"");

	private static final Pattern QT_LIST_INDENT = Pattern.compile("-qt-list-indent:\\s*([0-9]+)");

	/** Indent per list level in CEWE text units; Qt's default indent width is 40. */
	private static final int LIST_INDENT = 40;

	private McfText text;

	private List<FormattedTextParagraph> paras;

	public PageText(McfText text) {
		this.text = text;
		parseText();
	}

	@Override
	public float getLeftMM() {
		return text.getArea().getLeft() / 10.0f;
	}

	@Override
	public float getTopMM() {
		return text.getArea().getTop() / 10.0f;
	}

	@Override
	public int getZPosition() {
		return text.getArea().getZPosition();
	}

	private void parseText() {
		// parse text out of content
		String htmlText = text.getHtmlContent();
		// Ignore indentation before tags in pretty-printed HTML, keeping inline spaces.
		htmlText = htmlText.replaceAll("[\\r\\n]+[ \t]+(?=<)", "");
		htmlText = htmlText.replaceAll("\\n", "");
		htmlText = htmlText.replaceAll("\\r", "");
		// Qt writes list items with two style attributes (character format, then
		// block format); HTML parsers keep only the first, so merge them.
		htmlText = DUPLICATE_STYLE.matcher(htmlText).replaceAll("style=\"$1;$2\"");
		log.debug("processing html" +htmlText);
		paras = new Vector<FormattedTextParagraph>();
		Document doc = Jsoup.parse(htmlText);
		Elements body = doc.select("body");
		log.debug("body ="+body.toString());
		String bodystyle = body.attr("style");
		if(bodystyle != null && bodystyle.length() >0) {
			int fontNameIndex = bodystyle.indexOf("font-family:")+12;
			int fontSizeIndex = bodystyle.indexOf("font-size")-2;
			String fontname= bodystyle.substring(fontNameIndex+1,fontSizeIndex-1);
			if(fontname.contains("MS Shell Dlg")){
				log.debug("body fontname = "+fontname);
				log.debug("body style="+bodystyle);
				log.debug("replacing body fontname = "+fontname + "with Calibri");
				bodystyle = bodystyle.replace(fontname, "Calibri");
			}
		}
		setBodyStyle(bodystyle);
		// <table> contains margin-information, which is parsed here
		Element table = body.select("table").first();
		if(table != null) {
			String tablestyle = table.attr("style");
			log.debug("tablestyle="+tablestyle);
			setTableMargins(tablestyle);
		}
		for (Element block : body.first().children()) {
			if (isList(block)) {
				addList(block, 1);
				continue;
			}
			Elements paragraphs = block.select("p");
			if (paragraphs.isEmpty() && !block.select("span").isEmpty())
				addInlineParagraph(block, new FormattedTextParagraph());

			for (Element paragraph : paragraphs) {
				FormattedTextParagraph formatted = new FormattedTextParagraph();
				switch (paragraph.attr("align")) {
				case "center":
					formatted.setAlignment(Alignment.CENTER);
					break;
				case "right":
					formatted.setAlignment(Alignment.RIGHT);
					break;
				case "justify":
					formatted.setAlignment(Alignment.JUSTIFY);
					break;
				default:
					break;
				}
				if (paragraph.select("span, br").isEmpty()) {
					formatted.addText(createFormattedText(paragraph.text(), ""));
					paras.add(formatted);
				} else {
					addInlineParagraph(paragraph, formatted);
				}
			}
		}
	}

	private void addInlineParagraph(Element root, FormattedTextParagraph paragraph) {
		int previousParagraphCount = paras.size();
		FormattedTextParagraph last = appendInlineText(root, paragraph, "", root.attr("style"));
		if (!last.isEmpty() || paras.size() == previousParagraphCount)
			paras.add(last);
	}

	private FormattedTextParagraph appendInlineText(Element element, FormattedTextParagraph paragraph,
			String spanStyle, String paragraphStyle) {
		if ("span".equals(element.tagName()))
			spanStyle += ";" + element.attr("style");

		// Read sibling text and inline elements in document order, preserving spaces between runs.
		for (Node child : element.childNodes()) {
			if (child instanceof TextNode textNode) {
				paragraph.addText(createFormattedText(textNode.getWholeText(), spanStyle));
			} else if (child instanceof Element inline) {
				if ("br".equals(inline.tagName())) {
					if (paragraph.isEmpty())
						paragraph.addText(createFormattedText(" ", paragraphStyle + ";" + spanStyle));
					paras.add(paragraph);
					FormattedTextParagraph next = paragraph.createEmptyCopy();
					paragraph.setSpaceAfter(0);
					paragraph = next;
				} else {
					paragraph = appendInlineText(inline, paragraph, spanStyle, paragraphStyle);
				}
			}
		}
		return paragraph;
	}

	private static boolean isList(Element element) {
		return "ul".equals(element.tagName()) || "ol".equals(element.tagName());
	}

	/**
	 * Adds every list item as its own paragraph with a marker and a hanging
	 * indent of {@value #LIST_INDENT} units per level, like the Qt rich text
	 * written by CEWE. The item style gives the font; its margins become the
	 * space around the paragraph.
	 */
	private void addList(Element list, int level) {
		Matcher qtIndent = QT_LIST_INDENT.matcher(list.attr("style"));
		int indentLevel = qtIndent.find() ? Math.max(level, Integer.parseInt(qtIndent.group(1))) : level;
		String type = cssValue(list.attr("style"), "list-style-type");
		boolean ordered = "ol".equals(list.tagName());
		int number = 1;
		try {
			if (!list.attr("start").isEmpty())
				number = Integer.parseInt(list.attr("start").trim());
		} catch (NumberFormatException e) {
			// keep 1
		}
		for (Element item : list.children()) {
			if (!"li".equals(item.tagName()))
				continue;
			String style = item.attr("style");
			String fontStyle = style.replaceAll("(?i)margin-[a-z]+\\s*:[^;]*;?", "");
			FormattedTextParagraph paragraph = new FormattedTextParagraph();
			paragraph.setBullet(listMarker(ordered, type, number++));
			paragraph.setIndent(LIST_INDENT * indentLevel);
			paragraph.setSpaceBefore(cssPixels(cssValue(style, "margin-top")));
			paragraph.setSpaceAfter(cssPixels(cssValue(style, "margin-bottom")));
			Element content = item.clone();
			for (Element nested : content.children()) {
				if (isList(nested))
					nested.remove();
			}
			int previousParagraphCount = paras.size();
			FormattedTextParagraph last = appendInlineText(content, paragraph, fontStyle, fontStyle);
			if (!last.isEmpty() || paras.size() == previousParagraphCount)
				paras.add(last);
			for (Element nested : item.children()) {
				if (isList(nested))
					addList(nested, indentLevel + 1);
			}
		}
	}

	private static String listMarker(boolean ordered, String type, int number) {
		if (type == null)
			type = ordered ? "decimal" : "disc";
		switch (type) {
		case "circle":
			return "\u25e6";
		case "square":
			return "\u25aa";
		case "lower-alpha":
			return number >= 1 && number <= 26 ? (char) ('a' + number - 1) + "." : number + ".";
		case "upper-alpha":
			return number >= 1 && number <= 26 ? (char) ('A' + number - 1) + "." : number + ".";
		case "decimal":
			return number + ".";
		default:
			return ordered ? number + "." : "\u2022";
		}
	}

	private static String cssValue(String css, String name) {
		for (String pair : css.split(";")) {
			int colon = pair.indexOf(':');
			if (colon > 0 && pair.substring(0, colon).trim().equalsIgnoreCase(name))
				return pair.substring(colon + 1).trim();
		}
		return null;
	}

	private static float cssPixels(String value) {
		if (value == null || !value.matches("[0-9.]+px"))
			return 0;
		return Float.parseFloat(value.substring(0, value.length() - 2));
	}

	/** Draws the list marker so that it ends one space before the item text. */
	private static void drawBullet(String bullet, AttributedCharacterIterator paragraph, FontRenderContext frc,
			Graphics2D graphics, float textX, int minX, float baseline) {
		paragraph.first();
		AttributedString marker = new AttributedString(bullet + " ", paragraph.getAttributes());
		TextLayout layout = new TextLayout(marker.getIterator(), frc);
		layout.draw(graphics, Math.max(minX, textX - layout.getAdvance()), baseline);
	}

	@Override
	public boolean isVectorGraphic() {
		return true;
	}

	@Override
	public void renderAsSvgElement(Writer writer, PageRenderContext context) throws IOException {
		// TODO Auto-generated method stub
	}

	@Override
	public BufferedImage renderAsBitmap(PageRenderContext context,
			Point drawOffsetPixels, int widthPX, int heightPX) throws IOException {
		context.getLog().debug("Rendering text");
		int width = context.toPixel(text.getArea().getWidth() / 10.0f);
		int height = context.toPixel(text.getArea().getHeight() / 10.0f);

		BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = img.createGraphics();
		// Position of the text is determined by <table> margins if available
		int curY = cssToPixel(context, marginTop);
		int x = context.toPixel(text.getIndentMargin() / 10.0f);

		Rectangle rc = new Rectangle(x, 0, width , height);

		// CEWE centres the whole text block; the table margin-top is only a cached layout value
		if (text.getAlignment() != null && text.getAlignment().contains("ALIGNVCENTER")) {
			BufferedImage scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
			Graphics2D sg = scratch.createGraphics();
			int textBottom = 0;
			Rectangle measureRc = new Rectangle(x, 0, width, Integer.MAX_VALUE / 2);
			for (FormattedTextParagraph para : paras) {
				textBottom = drawParagraph(para, sg, measureRc, textBottom, context);
			}
			sg.dispose();
			if (textBottom < height) {
				curY = (height - textBottom) / 2;
			}
		}

		// background color?
		if (text.getArea().getBackgroundColor() != null) {
			graphics.setColor(text.getArea().getBackgroundColor());
			graphics.fillRect(0, 0, width, height);
		}

		for (FormattedTextParagraph para : paras) {
			curY = drawParagraph(para, graphics, rc, curY, context);
			if (curY > height)
				break;
		}

		graphics.dispose();

		if (text.getArea().getRotation() != 0) {
			return ImageUtil.rotateImage(img,
					(float)Math.toRadians(text.getArea().getRotation()), drawOffsetPixels);
		}
		return img;
	}

	private int drawParagraph(FormattedTextParagraph para, Graphics2D graphics,
			Rectangle rc, int curY, PageRenderContext context) {
		// if empty paragraph
		if (para.isEmpty())
			return curY + para.getEmptyHeight(graphics, context);

		AttributedCharacterIterator paragraph = para.getCharacterIterator(context);
		int paragraphStart = paragraph.getBeginIndex();
		int paragraphEnd = paragraph.getEndIndex();
		FontRenderContext frc = graphics.getFontRenderContext();
		LineBreakMeasurer lineMeasurer = new LineBreakMeasurer(paragraph, frc);

		int marginLeftPX = cssToPixel(context, marginLeft);
		int marginRightPX = cssToPixel(context, marginRight);
		int indentPX = cssToPixel(context, para.getIndent());
		float breakWidth = rc.width - marginRightPX - marginLeftPX - indentPX;
		float drawPosY = curY + cssToPixel(context, para.getSpaceBefore());
		boolean firstLine = true;

		lineMeasurer.setPosition(paragraphStart);

		while (lineMeasurer.getPosition() < paragraphEnd
				&& drawPosY <= rc.y + rc.height) {
			TextLayout layout = lineMeasurer.nextLayout(breakWidth);
			// for justified style
			TextLayout justifiedLayout = layout.getJustifiedLayout(breakWidth);

			float drawPosX;

			switch (para.getAlignment()) {
			case CENTER:
				drawPosX = (rc.width - layout.getAdvance()) / 2.0f + rc.x -(marginLeftPX + marginRightPX)/2;
				break;
			case RIGHT:
				drawPosX = !layout.isLeftToRight() ? 0 : breakWidth
						- layout.getAdvance();
				drawPosX += rc.x ;
				break;
			case JUSTIFY:
				if (lineMeasurer.getPosition() < paragraphEnd)
					layout = justifiedLayout;
				// fallthrough
			default:
				drawPosX = layout.isLeftToRight() ? 0 : breakWidth
						- layout.getAdvance();
				drawPosX += rc.x ;
			}
			drawPosX += para.getAlignment() == Alignment.CENTER ? indentPX / 2.0f : indentPX;

			drawPosY += layout.getAscent() + cssToPixel(context, para.getMarginTop());
			layout.draw(graphics, drawPosX, drawPosY);
			if (firstLine && para.getBullet() != null) {
				drawBullet(para.getBullet(), paragraph, frc, graphics, drawPosX, rc.x, drawPosY);
			}
			firstLine = false;
			// TODO read margines from top bottom paragrapsh
			drawPosY += layout.getDescent() + layout.getLeading() + cssToPixel(context, para.getMarginBottom());
		}
		drawPosY += cssToPixel(context, para.getSpaceAfter());

		return (int)drawPosY;
	}
	
	//<body> style
	private boolean BODYSTYLE_bold = false;
	private boolean BODYSTYLE_italic = false;
	private boolean BODYSTYLE_underline = false;
	private float BODYSTYLE_fontSize = 12.0f;
	private String BODYSTYLE_fontFamily = "Arial";
	private Color BODYSTYLE_textColor = Color.black;

	private FormattedText createFormattedText(String text, String css) {
		// parse attributes out of css
		String[] avPairs = css.split(";");

		boolean bold = BODYSTYLE_bold;
		boolean italic = BODYSTYLE_italic;
		boolean underline = BODYSTYLE_underline;
		float fontSize = BODYSTYLE_fontSize;
		String fontFamily = BODYSTYLE_fontFamily;
		Color textColor = BODYSTYLE_textColor;
		int margintop = 0;
		int marginleft =0;
		int marginbottom=0;
		int marginright=0;

		for (String avp : avPairs) {
			avp = avp.trim();
			if (!avp.contains(":"))
				continue;
			String[] av = avp.split(":");
			if (av.length != 2)
				continue;
			String a = av[0].trim();
			String v = av[1].trim();

			try {
				if ("font-family".equalsIgnoreCase(a))
				{
					fontFamily = v.replace("'", "");
					if (fontFamily.contains(","))
						fontFamily = fontFamily.substring(0, fontFamily.indexOf(","));
				}
				if ("font-size".equalsIgnoreCase(a) && v.matches("[0-9.]+pt"))
					fontSize = Float.valueOf(v.substring(0, v.indexOf("pt"))).floatValue();
				if ("font-weight".equalsIgnoreCase(a))
					bold = Integer.valueOf(v).intValue() > 400;
				if ("text-decoration".equalsIgnoreCase(a))
					underline = "underline".equals(v);
				if ("color".equalsIgnoreCase(a))
					textColor = Color.decode(v);
				if ("font-style".equalsIgnoreCase(a))
					italic = "italic".equals(v);
				if ("margin-top".equalsIgnoreCase(a))
					margintop = Integer.valueOf(v.substring(0, v.indexOf("px"))).intValue();
				if ("margin-bottom".equalsIgnoreCase(a))
					marginbottom = Integer.valueOf(v.substring(0, v.indexOf("px"))).intValue();
				if ("margin-right".equalsIgnoreCase(a))
					marginright = Integer.valueOf(v.substring(0, v.indexOf("px"))).intValue();
				if ("margin-left".equalsIgnoreCase(a))
					marginleft = Integer.valueOf(v.substring(0, v.indexOf("px"))).intValue();
			}
			catch (Exception e) {
				// ignore invalid attributes
			}
		}

		// escape HTML entities in text, as they seem to be "double-encoded"
		// TODO this should be replaced by some utility function
		text = text.replace("&amp;", "&");
		text = text.replace("&quot;", "\"");
		text = text.replace("&lt;", "<");
		text = text.replace("&gt;", ">");
		return new FormattedText(text, bold, italic, underline, textColor, fontFamily, fontSize,
								margintop,marginright,marginbottom,marginleft);
	}
	
	private void setBodyStyle(String css) {
		// parse attributes out of css
		String[] avPairs = css.split(";");

		for (String avp : avPairs) {
			avp = avp.trim();
			if (!avp.contains(":"))
				continue;
			String[] av = avp.split(":");
			if (av.length != 2)
				continue;
			String a = av[0].trim();
			String v = av[1].trim();

			try {
				if ("font-family".equalsIgnoreCase(a))
				{
					BODYSTYLE_fontFamily = v.replace("'", "");
					if (BODYSTYLE_fontFamily.contains(","))
						BODYSTYLE_fontFamily = BODYSTYLE_fontFamily.substring(0, BODYSTYLE_fontFamily.indexOf(","));
				}
				if ("font-size".equalsIgnoreCase(a) && v.matches("[0-9.]+pt"))
					BODYSTYLE_fontSize = Float.valueOf(v.substring(0, v.indexOf("pt"))).floatValue();
				if ("font-weight".equalsIgnoreCase(a))
					BODYSTYLE_bold = Integer.valueOf(v).intValue() > 400;
				if ("text-decoration".equalsIgnoreCase(a))
					BODYSTYLE_underline = "underline".equals(v);
				if ("color".equalsIgnoreCase(a))
					BODYSTYLE_textColor = Color.decode(v);
				if ("font-style".equalsIgnoreCase(a))
					BODYSTYLE_italic = "italic".equals(v);
			}
			catch (Exception e) {
				// ignore invalid attributes
			}
		}

	}
	
	/**
	 * Converts a CSS length from the CEWE text HTML to pixels. CEWE lays out
	 * text in units of 1/10 mm, so <code>margin-top:35px</code> means 3.5 mm,
	 * independent of the rendering resolution.
	 */
	static int cssToPixel(PageRenderContext context, float cssPx) {
		return cssPx == 0 ? 0 : context.toPixel(cssPx / 10.0f);
	}

	// <table> margins, in CEWE text units (1/10 mm)
	private int marginTop = 0;
	private int marginLeft = 0;
	private int marginRight = 0;
	
	private void setTableMargins(String css) {
		// parse attributes out of css
		String[] avPairs = css.split(";");
		
		for (String avp : avPairs) {
			avp = avp.trim();
			if (!avp.contains(":"))
				continue;
			String[] av = avp.split(":");
			if (av.length != 2)
				continue;
			String a = av[0].trim();
			String v = av[1].trim();
			
			try{
				if (isValidMargin("margin-top",a,v))
					marginTop = getInt(v);
				if (isValidMargin("margin-left",a,v))
					marginLeft = getInt(v);
				if (isValidMargin("margin-right",a,v))
					marginRight = getInt(v);
			}
			catch (Exception e) {
				// ignore invalid attributes
			}
		}

	}
	private int getInt(String v){
		return Integer.valueOf(v.substring(0, v.indexOf("px"))).intValue();
	}

	private boolean isValidMargin(String s, String a, String v) {
		return s.equalsIgnoreCase(a) && v.matches("[0-9]+px");
	}
	
	public List<FormattedTextParagraph> getParas() {
		// TODO Auto-generated method stub
		return paras;
	}

}
