package net.sf.mcf2pdf.pagebuild;

import net.sf.mcf2pdf.mcfelements.impl.McfAreaImpl;
import net.sf.mcf2pdf.mcfelements.impl.McfTextImpl;
import net.sf.mcf2pdf.mcfglobals.McfResourceScanner;

import java.awt.Point;
import java.awt.image.BufferedImage;
import java.util.Collections;

import org.apache.commons.io.IOUtils;
import org.junit.Assert;
import org.junit.FixMethodOrder;
import org.junit.Ignore;
import org.junit.Test;
import org.junit.runners.MethodSorters;

@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class PageTextTest {

	// @Test
	@Test
	public void test_001NoSpanOnlnyParagraph() throws Exception {
		McfTextImpl text = new McfTextImpl();
		text.setHtmlContent(
				"<html><head></head><body><p align=\"justify\" style=\" margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\">OnlyParagraph</p></body></html>");
		PageText test01 = new PageText(text);
		Assert.assertTrue(test01.getParas().size() == 1);
		Assert.assertTrue(test01.getParas().get(0).getTexts().get(0).getText().equalsIgnoreCase("OnlyParagraph"));
	}

	@Test
	public void test_002MultiSpanOnewithOneParagraph() throws Exception {
		McfTextImpl text = new McfTextImpl();
		text.setHtmlContent(
				"<html><head></head><body><span style=\" font-size:8.25pt;\">FirstSpan</span><p align=\"justify\" style=\" margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\">SecondParagraph</p></body></html>");
		PageText test01 = new PageText(text);
		Assert.assertTrue(test01.getParas().size() == 2);
		Assert.assertTrue("First span should be First",test01.getParas().get(0).getTexts().get(0).getText().equalsIgnoreCase("FirstSpan"));
		Assert.assertTrue("Last span should be LAst",test01.getParas().get(1).getTexts().get(0).getText().equalsIgnoreCase("SecondParagraph"));
	}

	@Test
	public void test_003ParagraphPreservesTextAroundSpanAndFormatting() {
		McfTextImpl text = new McfTextImpl();
		text.setHtmlContent(
				"<body style=\"font-family:'Serif'; font-size:11pt; font-weight:600;\">"
				+ "<p>Caption <span style=\"font-weight:400; text-decoration:underline;\">1900</span> part two</p></body>");
		var runs = new PageText(text).getParas().get(0).getTexts();

		Assert.assertEquals(3, runs.size());
		Assert.assertEquals("Caption ", runs.get(0).getText());
		Assert.assertTrue(runs.get(0).isBold());
		Assert.assertEquals("1900", runs.get(1).getText());
		Assert.assertFalse(runs.get(1).isBold());
		Assert.assertTrue(runs.get(1).isUnderline());
		Assert.assertEquals(" part two", runs.get(2).getText());
		Assert.assertTrue(runs.get(2).isBold());
		Assert.assertFalse(runs.get(2).isUnderline());
	}

	@Test
	public void inlineBreakRetainsTextAndFormattingOnBothLines() {
		McfTextImpl text = new McfTextImpl();
		text.setHtmlContent("<p align=\"center\">First <span style=\"font-weight:600;\">bold<br>still bold</span> second</p>");

		var paragraphs = new PageText(text).getParas();
		Assert.assertEquals(2, paragraphs.size());
		Assert.assertEquals(FormattedTextParagraph.Alignment.CENTER, paragraphs.get(1).getAlignment());
		Assert.assertEquals("First ", paragraphs.get(0).getTexts().get(0).getText());
		Assert.assertEquals("bold", paragraphs.get(0).getTexts().get(1).getText());
		Assert.assertTrue(paragraphs.get(0).getTexts().get(1).isBold());
		Assert.assertEquals("still bold", paragraphs.get(1).getTexts().get(0).getText());
		Assert.assertTrue(paragraphs.get(1).getTexts().get(0).isBold());
		Assert.assertEquals(" second", paragraphs.get(1).getTexts().get(1).getText());
		Assert.assertFalse(paragraphs.get(1).getTexts().get(1).isBold());
	}

	@Test
	public void listItemsBecomeBulletedParagraphsWithTheirOwnStyle() {
		// Qt writes list items with two style attributes: font first, block margins second
		String item = "<li style=\" font-size:14pt;%s\" style=\" margin-top:0px; margin-bottom:12px;\">";
		McfTextImpl text = new McfTextImpl();
		text.setHtmlContent("<body style=\" font-family:'Serif'; font-size:10pt; font-weight:400;\">"
				+ "<p>Title</p>"
				+ "<ul style=\"margin-left: 0px; -qt-list-indent: 1;\">"
				+ item.formatted(" font-weight:700;") + "<span>1768</span><span style=\" font-weight:400;\"> first</span></li>"
				+ item.formatted("") + "<span style=\" font-weight:700;\">1770</span><span> second</span></li>"
				+ "</ul>"
				+ "<ol style=\"-qt-list-indent: 1;\">" + item.formatted("") + "<span>numbered</span></li></ol>"
				+ "</body>");

		var paragraphs = new PageText(text).getParas();
		Assert.assertEquals(4, paragraphs.size());
		Assert.assertNull(paragraphs.get(0).getBullet());

		FormattedTextParagraph first = paragraphs.get(1);
		Assert.assertEquals("•", first.getBullet());
		Assert.assertEquals(40f, first.getIndent(), 0f);
		Assert.assertEquals(12f, first.getSpaceAfter(), 0f);
		Assert.assertEquals("1768", first.getTexts().get(0).getText());
		Assert.assertEquals(14f, first.getTexts().get(0).getFontSize(), 0f);
		Assert.assertTrue(first.getTexts().get(0).isBold());
		Assert.assertEquals(" first", first.getTexts().get(1).getText());
		Assert.assertFalse(first.getTexts().get(1).isBold());
		Assert.assertEquals(0f, first.getMarginBottom(), 0f);

		FormattedTextParagraph second = paragraphs.get(2);
		Assert.assertEquals("1770", second.getTexts().get(0).getText());
		Assert.assertTrue(second.getTexts().get(0).isBold());
		Assert.assertFalse(second.getTexts().get(1).isBold());
		Assert.assertEquals("1.", paragraphs.get(3).getBullet());
	}

	@Test
	public void bulletedParagraphIsIndentedWhenDrawn() throws Exception {
		McfTextImpl text = new McfTextImpl();
		text.setHtmlContent("<body style=\" font-family:'Dialog'; font-size:20pt;\">"
				+ "<ul style=\"-qt-list-indent: 1;\"><li style=\" font-size:20pt;\"><span>IIII IIII IIII IIII IIII IIII</span></li></ul></body>");
		McfAreaImpl area = new McfAreaImpl();
		area.setWidth(600);
		area.setHeight(400);
		text.setArea(area);
		PageRenderContext context = new PageRenderContext(100, 1.0, new McfResourceScanner(Collections.emptyList()), null);
		BufferedImage image = new PageText(text).renderAsBitmap(context, new Point(0, 0), 0, 0);
		int indent = PageText.cssToPixel(context, 40);
		boolean bulletBeforeIndent = false;
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				if ((image.getRGB(x, y) >>> 24) > 128) {
					bulletBeforeIndent |= x < indent;
				}
			}
		}
		Assert.assertTrue("bullet drawn left of the item text", bulletBeforeIndent);
		// continuation lines start at the indent, not at the left edge
		int lastInkRow = -1;
		int lastRowMinX = Integer.MAX_VALUE;
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				if ((image.getRGB(x, y) >>> 24) > 128) {
					if (y != lastInkRow) {
						lastInkRow = y;
						lastRowMinX = x;
					}
				}
			}
		}
		Assert.assertTrue("wrapped line starts at " + lastRowMinX, lastRowMinX >= indent);
	}

	@Test
	public void test_004SpanNoParagraph() throws Exception {
		McfTextImpl text = new McfTextImpl();
		text.setHtmlContent(
				"<html><head></head><body><span style=\" font-size:8.25pt;\">OnlySpan</span></body></html>");
		PageText test01 = new PageText(text);
		Assert.assertTrue(test01.getParas().size() == 1);
		Assert.assertTrue(test01.getParas().get(0).getTexts().get(0).getText().equalsIgnoreCase("OnlySpan"));
	}
	@Ignore
	@Test
	// need change it later to support br in span only
	public void test_004SpanNoParagraphwithBR() throws Exception {
		McfTextImpl text = new McfTextImpl();
		text.setHtmlContent(
				"<html><head></head><body><span style=\" font-size:8.25pt;\">OnlySpan<br /></span></body></html>");
		PageText test01 = new PageText(text);
		Assert.assertTrue(test01.getParas().size() == 1);
		Assert.assertTrue(test01.getParas().get(0).getTexts().get(0).getText().equalsIgnoreCase("OnlySpan"));
	}
	
    @Test
    public void test_005LongSpanandParafraps() throws Exception {
    	McfTextImpl text = new McfTextImpl();
    	String html = IOUtils.toString(this.getClass().getClassLoader().getResourceAsStream("LongSpanAndParagraph.html"),
                "UTF-8");
    	text.setHtmlContent(
    			html
    			);
    	
    	PageText test01 = new PageText(text);
		Assert.assertTrue("First span should be First",test01.getParas().get(0).getTexts().get(0).getText().equalsIgnoreCase("FirstSpan"));
		Assert.assertTrue("Last span should be LAst",test01.getParas().get(23).getTexts().get(0).getText().equalsIgnoreCase("lastSpan"));
    }
    @Test
    public void test_006CheckingBodyFontFamilyNormal() throws Exception{
    	McfTextImpl text = new McfTextImpl();
		text.setHtmlContent(
				"<html><head></head><body style=\" font-family:'MyTestFont'; font-size:12pt; font-weight:400; font-style:normal;\"><p align=\"justify\" style=\" margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\">OnlyParagraph</p></body></html>");
		PageText test01 = new PageText(text);
		Assert.assertTrue(test01.getParas().size() == 1);
		Assert.assertTrue(test01.getParas().get(0).getTexts().get(0).getText().equalsIgnoreCase("OnlyParagraph"));
		Assert.assertTrue(test01.getParas().get(0).getTexts().get(0).getFontFamily().equalsIgnoreCase("MyTestFont"));
    }
    @Test
    public void test_006CheckingBodyFontFamilyWrong() throws Exception{
    	McfTextImpl text = new McfTextImpl();
		text.setHtmlContent(
				"<html><head></head><body style=\" font-family:'MS Shell Dlg 2'; font-size:12pt; font-weight:400; font-style:normal;\"><p align=\"justify\" style=\" margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\">OnlyParagraph</p></body></html>");
		PageText test01 = new PageText(text);
		Assert.assertTrue(test01.getParas().size() == 1);
		Assert.assertTrue(test01.getParas().get(0).getTexts().get(0).getText().equalsIgnoreCase("OnlyParagraph"));
		Assert.assertTrue(test01.getParas().get(0).getTexts().get(0).getFontFamily().equalsIgnoreCase("Calibri"));
    }

	@Test
	public void test_007TableNormal() throws Exception{
		McfTextImpl text = new McfTextImpl();
		text.setHtmlContent("<body style=\" font-family:'Calibri'; font-size:12pt; font-weight:400; font-style:normal;\">\n" +
				" <table style=\"-qt-table-type: root; margin-top:29px; margin-bottom:0px; margin-left:0px; margin-right:0px;\">\n" +
				"  <tbody>\n" +
				"   <tr>\n" +
				"    <td style=\"border: none;\"><p style=\" margin-top:0px; margin-bottom:0px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style=\" color:#000000;\">aaaaaa -aaaa,bbbbbb</span></p></td>\n" +
				"   </tr>\n" +
				"  </tbody>\n" +
				" </table>\n" +
				"</body>");
		PageText test01 = new PageText(text);
		Assert.assertTrue(test01.getParas().size() ==1);
	}
	@Test
	public void test_008Issue10WithFonts() throws Exception {
		McfTextImpl text = new McfTextImpl();
		text.setHtmlContent("html<!DOCTYPE HTML PUBLIC \"\n" +
				"-//W3C//DTD HTML 4.0//EN\" \"http://www.w3.org/TR/REC-html40/strict.dtd\"><html><he\n" +
				"ad><meta name=\"qrichtext\" content=\"1\" /><style type=\"text/css\">p, li { white-spa\n" +
				"ce: pre-wrap; }</style></head><body style=\" font-family:'Arial'; font-size:21pt;\n" +
				" font-weight:600; font-style:normal;\"><table style=\"-qt-table-type: root; margin\n" +
				"-top:0px; margin-bottom:0px; margin-left:0px; margin-right:0px;\"><tr><td style=\"\n" +
				"border: none;\"><p align=\"center\" style=\" margin-top:0px; margin-bottom:0px; marg\n" +
				"in-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style\n" +
				"=\" font-size:36pt; color:#ffffff;\">TEST</span></p></td></tr></table></body></htm\n" +
				"l>");
		PageText test08 = new PageText(text);
		Assert.assertTrue(test08.getParas().size()==1);
		Assert.assertTrue(test08.getParas().get(0).getTexts().get(0).getText().equalsIgnoreCase("TEST"));
	}
	@Test
	public void test_009Issue10WithPara01() throws Exception {
		McfTextImpl text = new McfTextImpl();
		text.setHtmlContent("<!DOCTYPE HTML PUBLIC \"-//W3C//DTD HTML 4.0//EN\" \"http://www.w3.org/TR/REC-html40/strict.dtd\"><html><head><meta name=\"qrichtext\" content=\"1\"/><style type=\"text/css\">p, li { white-space: pre-wrap; }</style></head><body style=\" font-family:'MS Shell Dlg 2'; font-size:9pt; font-weight:400; font-style:normal;\"><table style=\"-qt-table-type: root; margin-top:5px; margin-bottom:5px; margin-left:5px; margin-right:5px;\"><tr><td style=\"border: none;\"><p style=\" margin-top:0px; margin-bottom:0px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style=\" font-family:'Calibri';\">•</span><span style=\" font-family:'Calibri'; font-weight:600;\">TEST11</span></p><p style=\" margin-top:0px; margin-bottom:0px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style=\" font-family:'Calibri';\">AAA BBB CCC </span></p><p style=\" margin-top:0px; margin-bottom:0px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style=\" font-family:'Calibri';\">XXX DDD WWW. </span></p></td></tr></table></body></html>");
		PageText test09 = new PageText(text);
		Assert.assertTrue(test09.getParas().size()==3);
	//	Assert.assertTrue(test009.getParas().get(0).getTexts().get(0).getText().equalsIgnoreCase("TEST"));
	}

	@Test
	public void test_0010Issue10WithPara02() throws Exception {
		McfTextImpl text = new McfTextImpl();
		text.setHtmlContent("<!DOCTYPE HTML PUBLIC \"-//W3C//DTD HTML 4.0//EN\" \"http://www.w3.org/TR/REC-html40/strict.dtd\"><html><head><meta name=\"qrichtext\" content=\"1\"/><style type=\"text/css\">p, li { white-space: pre-wrap; }</style></head><body style=\" font-family:'MS Shell Dlg 2'; font-size:8pt; font-weight:400; font-style:italic;\"><table style=\"-qt-table-type: root; margin-top:5px; margin-bottom:5px; margin-left:5px; margin-right:5px;\"><tr><td style=\"border: none;\"><p style=\" margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style=\" font-size:18pt; font-style:normal;\"> </span><span style=\" font-size:18pt; font-style:normal; color:#1b7dd4;\">TEST12</span><span style=\" font-size:8.25pt; font-style:normal; color:#1b7dd4;\"> </span></p><p style=\"-qt-paragraph-type:empty; margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; font-size:8.25pt; font-style:normal; color:#1b7dd4;\"><br/></p><p style=\"-qt-paragraph-type:empty; margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; font-size:8.25pt; font-style:normal;\"><br/></p><p style=\"-qt-paragraph-type:empty; margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; font-size:8.25pt; font-style:normal;\"><br/></p><p style=\"-qt-paragraph-type:empty; margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; font-size:8.25pt; font-style:normal;\"><br/></p><p style=\"-qt-paragraph-type:empty; margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; font-size:8.25pt; font-style:normal;\"><br/></p><p style=\"-qt-paragraph-type:empty; margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; font-size:8.25pt; font-style:normal;\"><br/></p><p style=\"-qt-paragraph-type:empty; margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; font-size:8.25pt; font-style:normal;\"><br/></p><p style=\"-qt-paragraph-type:empty; margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; font-size:8.25pt; font-style:normal;\"><br/></p><p style=\"-qt-paragraph-type:empty; margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; font-size:8.25pt; font-style:normal;\"><br/></p><p style=\"-qt-paragraph-type:empty; margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; font-size:8.25pt; font-style:normal;\"><br/></p><p style=\" margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style=\" font-size:8.25pt; font-style:normal;\">CCCC</span></p><p style=\" margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style=\" font-size:8.25pt; font-style:normal;\">DDDD</span></p><p style=\" margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style=\" font-size:8.25pt; font-style:normal;\">EEEEE</span></p><p style=\" margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style=\" font-size:8.25pt; font-style:normal;\">FFFF</span></p><p style=\" margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style=\" font-size:8.25pt; font-style:normal;\">GGGG</span></p><p style=\" margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style=\" font-size:8.25pt; font-style:normal;\">HHHH</span></p><p style=\" margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style=\" font-size:8.25pt; font-style:normal;\">IIII</span></p><p style=\" margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style=\" font-size:8.25pt; font-style:normal;\">JJJJJ</span></p><p style=\" margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style=\" font-size:8.25pt; font-style:normal;\"> </span></p><p style=\" margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style=\" font-size:8.25pt; font-style:normal;\">KKKK</span></p><p style=\" margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style=\" font-size:8.25pt; font-style:normal;\">LLLL </span></p><p style=\"-qt-paragraph-type:empty; margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; font-size:8.25pt; font-style:normal;\"><br/></p><p style=\" margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style=\" font-size:8.25pt; font-style:normal;\">MMMMM</span></p><p style=\" margin-top:0px; margin-bottom:0px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; line-height:107%;\"><span style=\" font-family:'Calibri'; font-size:11pt; font-style:normal;\"> NNNNN</span></p><p style=\"-qt-paragraph-type:empty; margin-top:0px; margin-bottom:0px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; line-height:107%; font-family:'Calibri'; font-size:11pt; font-style:normal;\"><br/></p><p style=\"-qt-paragraph-type:empty; margin-top:0px; margin-bottom:0px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; line-height:107%; font-family:'Calibri'; font-size:11pt; font-style:normal;\"><br/></p><p style=\"-qt-paragraph-type:empty; margin-top:0px; margin-bottom:0px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; line-height:107%; font-family:'Calibri'; font-size:11pt; font-style:normal;\"><br/></p><p style=\"-qt-paragraph-type:empty; margin-top:0px; margin-bottom:0px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; line-height:107%; font-family:'Calibri'; font-size:11pt; font-style:normal;\"><br/></p><p style=\"-qt-paragraph-type:empty; margin-top:0px; margin-bottom:0px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; line-height:107%; font-family:'Calibri'; font-size:11pt; font-style:normal;\"><br/></p><p style=\"-qt-paragraph-type:empty; margin-top:0px; margin-bottom:0px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; line-height:107%; font-family:'Calibri'; font-size:11pt; font-style:normal;\"><br/></p><p style=\"-qt-paragraph-type:empty; margin-top:0px; margin-bottom:0px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; line-height:107%; font-family:'Calibri'; font-size:11pt; font-style:normal;\"><br/></p><p style=\"-qt-paragraph-type:empty; margin-top:0px; margin-bottom:0px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; line-height:107%; font-family:'Calibri'; font-size:11pt; font-style:normal;\"><br/></p><p style=\"-qt-paragraph-type:empty; margin-top:0px; margin-bottom:0px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; line-height:107%; font-family:'Calibri'; font-size:11pt; font-style:normal;\"><br/></p><p style=\"-qt-paragraph-type:empty; margin-top:0px; margin-bottom:0px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; line-height:107%; font-family:'Calibri'; font-size:11pt; font-style:normal;\"><br/></p><p style=\"-qt-paragraph-type:empty; margin-top:0px; margin-bottom:0px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; line-height:107%; font-family:'Calibri'; font-size:11pt; font-style:normal;\"><br/></p><p style=\"-qt-paragraph-type:empty; margin-top:0px; margin-bottom:0px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; line-height:107%; font-family:'Calibri'; font-size:11pt; font-style:normal;\"><br/></p><p style=\" margin-top:0px; margin-bottom:0px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px; line-height:107%;\"><span style=\" font-family:'Times New Roman'; font-size:18pt; font-style:normal; color:#1b7dd4;\">  </span><span style=\" font-size:18pt; font-style:normal; color:#1b7dd4;\">OOOO</span><span style=\" font-size:8.25pt; font-style:normal;\"> PPP</span></p><p style=\" margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style=\" font-size:8.25pt; font-style:normal;\">RRRR</span></p><p style=\" margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style=\" font-size:8.25pt; font-style:normal;\">SSSS</span></p><p style=\" margin-top:12px; margin-bottom:12px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\"><span style=\" font-size:8.25pt; font-style:normal;\">TTTT</span></p></td></tr></table></body></html>");
		PageText test10 = new PageText(text);
		//Assert.assertTrue(test10.getParas().size()==3);
		Assert.assertTrue(test10.getParas().get(0).getTexts().get(0).getText().equalsIgnoreCase(" "));
		Assert.assertTrue(test10.getParas().get(0).getTexts().get(1).getText().equalsIgnoreCase("TEST12"));
	}

	@Test
	public void test_009ParwithSpanAndText() throws Exception{
		McfTextImpl text = new McfTextImpl();
		text.setHtmlContent("<body style=\" font-family:'Calibri'; font-size:12pt; font-weight:400; font-style:normal;\">\n" +
				"<table style=\"-qt-table-type: root; margin-top:29px; margin-bottom:0px; margin-left:0px; margin-right:0px;\">\n" +
				"<tbody>\n" +
				"<tr>\n" +
				"<td style=\"border: none;\">" +
				"<p style=\" margin-top:0px; margin-bottom:0px; margin-left:0px; margin-right:0px; -qt-block-indent:0; text-indent:0px;\">" +
				"<span style=\" color:#000000;\">test01</span>test02</p></td>\n" +
				"</tr>\n" +
				"</tbody>\n" +
				"</table>\n" +
				"</body>");
		PageText test01 = new PageText(text);
		Assert.assertTrue(test01.getParas().size() ==1);
		Assert.assertTrue(test01.getParas().get(0).getTexts().get(0).getText().equalsIgnoreCase("test01"));
		Assert.assertTrue(test01.getParas().get(0).getTexts().get(1).getText().equalsIgnoreCase("test02"));
	}
   @Ignore
	@Test
	public void test_010Test01FileSpanLinesWithoutSPan() throws Exception {
		McfTextImpl text = new McfTextImpl();
		String html = IOUtils.toString(this.getClass().getClassLoader().getResourceAsStream("test01.html"),
				"UTF-8");
		text.setHtmlContent(
				html
		);

		PageText test01 = new PageText(text);
		Assert.assertTrue(test01.getParas().size()==1);
		Assert.assertTrue("First span should be First",test01.getParas().get(0).getTexts().get(0).getText().equalsIgnoreCase("Line01"));
		Assert.assertTrue("Last span should be LAst",test01.getParas().get(0).getTexts().get(1).getText().equalsIgnoreCase("Line02Line03Line04"));
	}
  @Ignore
	@Test
	public void test_011Test02Span() throws Exception {
		McfTextImpl text = new McfTextImpl();
		String html = IOUtils.toString(this.getClass().getClassLoader().getResourceAsStream("test02.html"),
				"UTF-8");
		text.setHtmlContent(
				html
		);

		PageText test02 = new PageText(text);
		Assert.assertTrue(test02.getParas().size()==24);
		Assert.assertTrue("First span should be First",test02.getParas().get(0).getTexts().get(1).getText().equalsIgnoreCase("01 SPAN"));
				Assert.assertTrue("Last span should be LAst",test02.getParas().get(22).getTexts().get(1).getText().equalsIgnoreCase("15 SPAN"));
			}

			@Test
			public void test_012VerticalCenterIgnoresTableMarginTop() throws Exception {
		BufferedImage centered = renderText("ALIGNVCENTER,ALIGNHCENTER");
		int[] rows = textRows(centered);
		int gapTop = rows[0];
		int gapBottom = centered.getHeight() - 1 - rows[1];

		Assert.assertTrue("text must be drawn", rows[1] > rows[0]);
		// glyph bounds differ slightly from the layout box (descent/leading), so allow some slack
		Assert.assertTrue("gaps top=" + gapTop + " bottom=" + gapBottom, Math.abs(gapTop - gapBottom) <= 10);
		Assert.assertTrue("must not use table margin-top 165, top gap=" + gapTop, gapTop < 100);
	}

	@Test
	public void test_013WithoutVerticalCenterUsesTableMarginTop() throws Exception {
		BufferedImage top = renderText("ALIGNHCENTER");
		int[] rows = textRows(top);

		Assert.assertTrue("text must be drawn", rows[1] > rows[0]);
		// margin-top:165px is 16.5 mm in CEWE text units (1/10 mm) = 65 px at 100 dpi
		Assert.assertTrue("text starts at the table margin, first row=" + rows[0], rows[0] >= 65 && rows[0] < 100);
	}

	@Test
	public void test_014TableMarginTopDoesNotDependOnResolution() throws Exception {
		int[] rows100 = textRows(renderText("ALIGNHCENTER", 100));
		int[] rows200 = textRows(renderText("ALIGNHCENTER", 200));

		// same position in mm: twice as many pixels at twice the resolution
		Assert.assertTrue("first row 100 dpi=" + rows100[0] + ", 200 dpi=" + rows200[0],
				Math.abs(rows200[0] - 2 * rows100[0]) <= 4);
	}

	private static BufferedImage render(String body, float widthUnits, float heightUnits, int dpi) throws Exception {
		McfTextImpl text = new McfTextImpl();
		text.setHtmlContent("<html><body style=\" font-family:'Dialog'; font-size:12pt;\">" + body + "</body></html>");
		McfAreaImpl area = new McfAreaImpl();
		area.setWidth(widthUnits);
		area.setHeight(heightUnits);
		text.setArea(area);
		PageRenderContext context = new PageRenderContext(dpi, 1.0, new McfResourceScanner(Collections.emptyList()), null);
		return new PageText(text).renderAsBitmap(context, new Point(0, 0), 0, 0);
	}

	/** Start rows of the ink runs (text lines) of an image. */
	private static java.util.List<Integer> inkLines(BufferedImage img) {
		java.util.List<Integer> lines = new java.util.ArrayList<Integer>();
		boolean inLine = false;
		for (int y = 0; y < img.getHeight(); y++) {
			boolean ink = false;
			for (int x = 0; x < img.getWidth() && !ink; x++)
				ink = (img.getRGB(x, y) >>> 24) > 128;
			if (ink && !inLine)
				lines.add(y);
			inLine = ink;
		}
		return lines;
	}

	private static int firstInkColumn(BufferedImage img, int fromRow, int toRow) {
		for (int x = 0; x < img.getWidth(); x++)
			for (int y = fromRow; y < toRow; y++)
				if ((img.getRGB(x, y) >>> 24) > 128)
					return x;
		return -1;
	}

	@Test
	public void paragraphMarginsAreReadAndCollapsedLikeQt() throws Exception {
		McfTextImpl text = new McfTextImpl();
		text.setHtmlContent("<p style=\" margin-top:12px; margin-bottom:6px;\"><span>A</span></p>"
				+ "<p style=\"-qt-paragraph-type:empty; margin-top:0px; margin-bottom:30px;\"><br /></p>");
		java.util.List<FormattedTextParagraph> paras = new PageText(text).getParas();
		Assert.assertEquals(2, paras.size());
		Assert.assertEquals(12, paras.get(0).getSpaceBefore(), 0.01);
		Assert.assertEquals(6, paras.get(0).getSpaceAfter(), 0.01);
		Assert.assertEquals("empty paragraph keeps its bottom margin", 30, paras.get(1).getSpaceAfter(), 0.01);

		// 10 mm between the paragraphs: the larger of the two margins, not their sum
		String p = "<p style=\" margin-top:%dpx; margin-bottom:%dpx;\"><span>I</span></p>";
		java.util.List<Integer> collapsed = inkLines(render(String.format(p, 0, 100) + String.format(p, 100, 0), 400, 600, 254));
		java.util.List<Integer> single = inkLines(render(String.format(p, 0, 0) + String.format(p, 100, 0), 400, 600, 254));
		Assert.assertEquals(2, collapsed.size());
		Assert.assertEquals(collapsed.get(1) - collapsed.get(0), single.get(1) - single.get(0), 1);
		java.util.List<Integer> none = inkLines(render(String.format(p, 0, 0) + String.format(p, 0, 0), 400, 600, 254));
		Assert.assertEquals(100, (single.get(1) - single.get(0)) - (none.get(1) - none.get(0)), 1);
	}

	@Test
	public void tabsMoveTheTextToStopsEveryEightMillimetres() throws Exception {
		// 254 dpi: one pixel per CEWE unit (1/10 mm)
		BufferedImage plain = render("<p><span>I</span></p>", 600, 200, 254);
		BufferedImage tabbed = render("<p><span>\tI</span></p>", 600, 200, 254);
		BufferedImage twoTabs = render("<p><span>I\t\tI</span></p>", 600, 200, 254);
		int x0 = firstInkColumn(plain, 0, plain.getHeight());
		Assert.assertEquals(80, firstInkColumn(tabbed, 0, tabbed.getHeight()) - x0, 1);
		int lastInk = -1;
		for (int x = 0; x < twoTabs.getWidth(); x++)
			for (int y = 0; y < twoTabs.getHeight(); y++)
				if ((twoTabs.getRGB(x, y) >>> 24) > 128)
					lastInk = x;
		Assert.assertTrue("second I at the stop at 16 mm: " + (lastInk - x0), Math.abs(lastInk - x0 - 160) < 15);
	}

	@Test
	public void discBulletIsAThirdOfTheLineSpacing() throws Exception {
		BufferedImage img = render("<ul style=\"-qt-list-indent: 1;\"><li style=\" font-size:24pt;\"><span>I</span></li></ul>",
				600, 300, 254);
		// the bullet is left of the list indent (40 units)
		int left = firstInkColumn(img, 0, img.getHeight());
		int right = left;
		int top = Integer.MAX_VALUE, bottom = -1;
		for (int x = left; x < 40; x++)
			for (int y = 0; y < img.getHeight(); y++)
				if ((img.getRGB(x, y) >>> 24) > 128) {
					right = Math.max(right, x);
					top = Math.min(top, y);
					bottom = Math.max(bottom, y);
				}
		java.awt.Font font = new java.awt.Font("Dialog", java.awt.Font.PLAIN, 1).deriveFont(24f / 72 * 254);
		java.awt.font.LineMetrics lm = font.getLineMetrics("x", new java.awt.font.FontRenderContext(null, true, true));
		float expected = (lm.getAscent() + lm.getDescent() + lm.getLeading()) / 3;
		Assert.assertEquals(expected, right - left + 1, 2);
		Assert.assertEquals(expected, bottom - top + 1, 2);
	}

	@Test
	public void lineBreaksDoNotDependOnTheResolution() throws Exception {
		String body = "<p><span>Mama Franciszka - Maria Tobiasz z domu Harchut urodziła się 3 sierpnia 1886 roku w Zagórzycach,"
				+ " była córką Szymona Harchuta i Zofii Harchut z domu Baran, miała sześcioro rodzeństwa.</span></p>";
		int lines60 = inkLines(render(body, 700, 600, 60)).size();
		for (int dpi : new int[] { 72, 100, 150, 300 }) {
			Assert.assertEquals("lines at " + dpi + " dpi", lines60, inkLines(render(body, 700, 600, dpi)).size());
		}
	}

	private static BufferedImage renderText(String alignment) throws Exception {
		return renderText(alignment, 100);
	}

	private static BufferedImage renderText(String alignment, int dpi) throws Exception {
		McfTextImpl text = new McfTextImpl();
		text.setHtmlContent("<html><body style=\" font-family:'Serif'; font-size:16pt;\">"
				+ "<table style=\"-qt-table-type: root; margin-top:165px; margin-bottom:5px; margin-left:5px; margin-right:5px;\">"
				+ "<tr><td><p align=\"center\" style=\" margin-top:0px; margin-bottom:0px;\"><span style=\" font-size:16pt; color:#000000;\">3 listopada 2003</span></p>"
				+ "<p align=\"center\" style=\" margin-top:0px; margin-bottom:0px;\"><span style=\" font-size:16pt; color:#000000;\">Krysia i jej prababcia</span></p>"
				+ "</td></tr></table></body></html>");
		text.setAlignment(alignment);
		text.setIndentMargin(5);
		McfAreaImpl area = new McfAreaImpl();
		area.setLeft(0);
		area.setTop(0);
		area.setWidth(953);
		area.setHeight(472);
		text.setArea(area);

		PageRenderContext context = new PageRenderContext(dpi, 1.0, new McfResourceScanner(Collections.emptyList()), null);
		return new PageText(text).renderAsBitmap(context, new Point(0, 0), 0, 0);
	}

	/** Returns the first and last pixel row containing any non-transparent pixel. */
	private static int[] textRows(BufferedImage img) {
		int first = -1;
		int last = -1;
		for (int y = 0; y < img.getHeight(); y++) {
			for (int x = 0; x < img.getWidth(); x++) {
				if ((img.getRGB(x, y) >>> 24) != 0) {
					if (first < 0) {
						first = y;
					}
					last = y;
					break;
				}
			}
		}
		return new int[] { first, last };
	}

}
