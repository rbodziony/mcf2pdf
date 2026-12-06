package net.sf.mcf2pdf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import net.sf.mcf2pdf.mcfelements.McfPage;

/** Folded cards and playing cards: one PDF page per record, upright, in production order. */
public class SinglePageProductTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void foldedCardFromLegacyCatalogueIsUprightInProductionOrder() throws Exception {
        File install = install("legacy/EC201S10.xml", """
                <description><product name='EC201S10' class='card' binding='calendar_simplex'>
                  <productionnumbering>2,1</productionnumbering>
                </product></description>
                """);
        File images = tmp.newFolder("images");
        ImageIO.write(solid(Color.RED), "png", new File(images, "red.png"));
        ImageIO.write(solid(Color.BLUE), "png", new File(images, "blue.png"));
        // 140 x 100 mm records; a 20 x 20 mm square in the top left corner of each
        File project = project("""
                <fotobook imagedir='images' productname='EC201S10' version='3.0'>
                  <page type='normalpage' pagenr='1' rotation='90'>
                    <bundlesize width='1400' height='1000'/>%s
                  </page>
                  <page type='normalpage' pagenr='2' rotation='270'>
                    <bundlesize width='1400' height='1000'/>%s
                  </page>
                </fotobook>
                """.formatted(imageArea("red.png"), imageArea("blue.png")));

        String fo = convert(install, project);

        // portrait pages: 100 x 140 mm at 60 DPI
        assertEquals(2, count(fo, "<fo:page-sequence"));
        assertTrue(fo, fo.contains("page-width=\"236px\" page-height=\"331px\""));
        List<BufferedImage> pages = renderedPages(fo);
        assertEquals(2, pages.size());
        // record 2 (front) comes first; turned by 270 degrees its top left corner is bottom left
        assertColor(Color.BLUE, pages.get(0), 10, 320);
        assertColor(Color.WHITE, pages.get(0), 225, 10);
        // record 1 turned by 90 degrees: the corner is at the top right
        assertColor(Color.RED, pages.get(1), 225, 10);
        assertColor(Color.WHITE, pages.get(1), 10, 320);
    }

    @Test
    public void playingCardsAreNotPairedAndRenderTheirSvgFaces() throws Exception {
        File install = install("PLC53.xml", """
                <description><product name='PLC53' class='playing_card' binding='calendar_simplex'/></description>
                """);
        String face = "&lt;svg width='50' height='80'&gt;&lt;g cewe:layertype='render'&gt;"
                + "&lt;rect x='0' y='0' width='25' height='80' style='fill:#ff0000'/&gt;&lt;/g&gt;&lt;/svg&gt;";
        File project = project("""
                <fotobook imagedir='' productname='PLC53' version='4.0'>
                  <page type='normalpage' pagenr='1'>
                    <bundlesize width='500' height='800'/>
                    <area areatype='svgarea'>
                      <position left='0' top='0' width='500' height='800' rotation='0' zposition='101'/>
                      <svg cssSheet='' customCssSheet=''><SVG_IMAGE_CALENDAR><svgDocument>%s</svgDocument></SVG_IMAGE_CALENDAR></svg>
                    </area>
                  </page>
                  <page type='normalpage' pagenr='2'><bundlesize width='500' height='800'/></page>
                </fotobook>
                """.formatted(face));

        String fo = convert(install, project);

        List<BufferedImage> pages = renderedPages(fo);
        assertEquals(2, pages.size());
        assertEquals(118, pages.get(0).getWidth());
        assertEquals(189, pages.get(0).getHeight());
        assertColor(Color.RED, pages.get(0), 20, 90);
        assertColor(Color.WHITE, pages.get(0), 100, 90);
        assertColor(Color.WHITE, pages.get(1), 20, 90);
    }

    @Test
    public void productionOrderNeedsACompleteNumbering() {
        McfPage first = mock(McfPage.class);
        McfPage second = mock(McfPage.class);
        McfPage third = mock(McfPage.class);
        List<McfPage> pages = Arrays.asList(first, second, third);

        assertEquals(Arrays.asList(third, first, second), Mcf2FoConverter.productionOrder(pages, Arrays.asList(2, 3, 1)));
        assertSame(pages, Mcf2FoConverter.productionOrder(pages, Arrays.asList(2, 1)));
        assertSame(pages, Mcf2FoConverter.productionOrder(pages, Arrays.asList(1, 1, 2)));
        assertSame(pages, Mcf2FoConverter.productionOrder(pages, Collections.<Integer>emptyList()));
    }

    private File install(String productFile, String definition) throws Exception {
        File install = tmp.newFolder("install");
        File products = new File(install, "Resources/products");
        File file = new File(products, productFile);
        assertTrue(file.getParentFile().mkdirs());
        Files.writeString(file.toPath(), definition);
        return install;
    }

    private File project(String xml) throws Exception {
        File project = tmp.newFile("project.mcf");
        Files.writeString(project.toPath(), xml);
        return project;
    }

    private static String imageArea(String file) {
        return """
                <area areatype='imagearea'>
                  <position left='0' top='0' width='200' height='200' rotation='0' zposition='1'/>
                  <image filename='%s'><cutout left='0' top='0' scale='1'/></image>
                </area>""".formatted(file);
    }

    private String convert(File install, File project) throws Exception {
        Mcf2FoConverter converter = new Mcf2FoConverter(install, tmp.newFolder("cache"),
                tmp.newFolder("render"), tmp.newFolder("hps"));
        ByteArrayOutputStream fo = new ByteArrayOutputStream();
        converter.convert(project, fo, 60, true, false, -1, 1.0);
        return fo.toString(StandardCharsets.UTF_8);
    }

    private static List<BufferedImage> renderedPages(String fo) throws Exception {
        List<BufferedImage> pages = new java.util.ArrayList<BufferedImage>();
        Matcher m = Pattern.compile("background-image=\"file:///([^\"]+)\"").matcher(fo);
        while (m.find()) {
            pages.add(ImageIO.read(new File(m.group(1))));
        }
        return pages;
    }

    private static BufferedImage solid(Color color) {
        BufferedImage image = new BufferedImage(200, 200, BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = image.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, 200, 200);
        g.dispose();
        return image;
    }

    private static int count(String text, String part) {
        return text.split(Pattern.quote(part), -1).length - 1;
    }

    private static void assertColor(Color expected, BufferedImage image, int x, int y) {
        Color actual = new Color(image.getRGB(x, y));
        int difference = Math.abs(expected.getRed() - actual.getRed())
                + Math.abs(expected.getGreen() - actual.getGreen()) + Math.abs(expected.getBlue() - actual.getBlue());
        assertTrue("Expected " + expected + " at " + x + "," + y + " but got " + actual, difference < 40);
    }
}
