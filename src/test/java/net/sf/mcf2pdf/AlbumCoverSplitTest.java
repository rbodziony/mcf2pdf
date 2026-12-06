package net.sf.mcf2pdf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import javax.imageio.ImageIO;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class AlbumCoverSplitTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void bookletCoverKeepsTheFoldAndOuterEdgesAtOddRasterWidth() throws Exception {
        String fo = exportCover(false, 410);
        BufferedImage front = ImageIO.read(new File(tmp.getRoot(), "render/1.jpg"));
        BufferedImage back = ImageIO.read(new File(tmp.getRoot(), "render/4.jpg"));

        // The 410 mm cover rounds to 969 px at 60 DPI. Both output pages must
        // accommodate the wider crop while preserving the stripe across the fold.
        assertTrue(fo.contains("master-name=\"cover\" page-width=\"485px\" page-height=\"484px\""));
        assertEquals(485, front.getWidth());
        assertEquals(485, back.getWidth());
        assertColor(Color.BLUE, front, 50, 50);
        assertColor(Color.RED, back, 50, 50);
        assertColor(Color.GREEN, front, 0, 242);
        assertColor(Color.GREEN, back, 484, 242);
        assertColor(Color.MAGENTA, front, 484, 50);
    }

    @Test
    public void squareBookletCoverFitsPortraitA4DespiteOddRasterWidth() throws Exception {
        String fo = exportCover(true, 410);
        assertTrue(fo.contains("master-name=\"cover\" page-width=\"496px\" page-height=\"702px\""));
    }

    @Test
    public void hardcoverCutsOutTheSpineUsingTheSavedCoverWidth() throws Exception {
        exportCover(false, 430);
        BufferedImage front = ImageIO.read(new File(tmp.getRoot(), "render/1.jpg"));
        BufferedImage back = ImageIO.read(new File(tmp.getRoot(), "render/4.jpg"));

        // A 410 mm spread plus 4 mm of wrap on each side leaves a 12 mm spine
        // in this cover. The catalogue's 8 mm spine is for a different cover size.
        assertEquals(494, front.getWidth());
        assertEquals(494, back.getWidth());
        assertColor(Color.BLUE, front, 2, 242);
        assertColor(Color.RED, back, 491, 242);
    }

    private String exportCover(boolean a4, int coverWidth) throws Exception {
        boolean booklet = coverWidth == 410;
        String product = booklet ? "ALB29" : "ALB15";
        String binding = booklet ? "booklet" : "hardcover";
        File install = tmp.newFolder("install");
        File legacy = new File(install, "Resources/products/legacy");
        assertTrue(legacy.mkdirs());
        Files.writeString(new File(legacy.getParentFile(), product + ".xml").toPath(),
                "<description><product name='%s' binding='%s'/></description>".formatted(product, binding));
        Files.writeString(new File(legacy, product + ".xml").toPath(), """
                <description><product name='%s' binding='%s' coverextrahorizontal='%d' pageBinding='%s'>
                  <spines><spine pages='2' width='%d'/></spines>
                </product></description>
                """.formatted(product, binding, booklet ? 0 : 40, booklet ? "stapled" : "glue", booklet ? 0 : 80));

        BufferedImage artwork = new BufferedImage(coverWidth, 205, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = artwork.createGraphics();
        int frontStart = booklet ? 205 : 221;
        g.setColor(Color.RED);
        g.fillRect(0, 0, frontStart, 205);
        g.setColor(Color.BLUE);
        g.fillRect(frontStart, 0, coverWidth - frontStart, 205);
        g.setColor(Color.GREEN);
        if (booklet) {
            g.fillRect(195, 80, 20, 45);
        } else {
            g.fillRect(209, 0, 12, 205);
        }
        g.setColor(Color.MAGENTA);
        g.fillRect(coverWidth - 10, 0, 10, 205);
        g.dispose();
        File images = tmp.newFolder("images");
        ImageIO.write(artwork, "png", new File(images, "cover.png"));

        File project = tmp.newFile("cover.mcf");
        Files.writeString(project.toPath(), """
                <fotobook imagedir='images' productname='%s_test' programversion='6003007' version='3.0'>
                  <page type='fullcover' pagenr='0'>
                    <bundlesize width='%d' height='2050'/>
                    <area areatype='imagearea'>
                      <position left='0' top='0' width='%d' height='2050' rotation='0' zposition='1'/>
                      <image filename='cover.png'><cutout left='0' top='0' scale='10'/></image>
                    </area>
                  </page>
                  <page type='fullcover' pagenr='0'><bundlesize width='%d' height='2050'/></page>
                  <page type='emptypage' pagenr='0'><bundlesize width='4100' height='2050'/></page>
                  <page type='normalpage' pagenr='1'><bundlesize width='4100' height='2050'/></page>
                  <page type='normalpage' pagenr='2'><bundlesize width='4100' height='2050'/></page>
                  <page type='emptypage' pagenr='3'><bundlesize width='4100' height='2050'/></page>
                </fotobook>
                """.formatted(product, coverWidth * 10, coverWidth * 10, coverWidth * 10));

        Mcf2FoConverter converter = new Mcf2FoConverter(install, tmp.newFolder("cache"),
                tmp.newFolder("render"), tmp.newFolder("hps"));
        converter.setSplitCover(true);
        converter.setSplitToA4(a4);
        ByteArrayOutputStream fo = new ByteArrayOutputStream();
        converter.convert(project, fo, 60, false, false, -1, 1.0);
        return fo.toString(StandardCharsets.UTF_8);
    }

    private static void assertColor(Color expected, BufferedImage image, int x, int y) {
        Color actual = new Color(image.getRGB(x, y));
        int difference = Math.abs(expected.getRed() - actual.getRed())
                + Math.abs(expected.getGreen() - actual.getGreen()) + Math.abs(expected.getBlue() - actual.getBlue());
        assertTrue("Expected " + expected + " at " + x + "," + y + " but got " + actual, difference < 40);
    }
}
