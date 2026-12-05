package net.sf.mcf2pdf.pagebuild;

import net.sf.mcf2pdf.mcfelements.McfArea;
import net.sf.mcf2pdf.mcfelements.McfImage;
import net.sf.mcf2pdf.mcfelements.impl.McfFotobookImpl;
import net.sf.mcf2pdf.testutil.McfTestSupport;
import org.junit.Test;
import org.junit.Assert;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import org.mockito.Mockito;
import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.awt.Point;

public class PageImageTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void testGetLeftMM() {
        McfImage image = Mockito.mock(McfImage.class);
        McfArea area = Mockito.mock(McfArea.class);
        Mockito.when(image.getArea()).thenReturn(area);
        Mockito.when(area.getLeft()).thenReturn(100f);
        PageImage pageImage = new PageImage(image);
        Assert.assertEquals(10.0f, pageImage.getLeftMM(), 0.01f);
    }

    @Test
    public void testGetTopMM() {
        McfImage image = Mockito.mock(McfImage.class);
        McfArea area = Mockito.mock(McfArea.class);
        Mockito.when(image.getArea()).thenReturn(area);
        Mockito.when(area.getTop()).thenReturn(200f);
        PageImage pageImage = new PageImage(image);
        Assert.assertEquals(20.0f, pageImage.getTopMM(), 0.01f);
    }

    @Test
    public void testGetZPosition() {
        McfImage image = Mockito.mock(McfImage.class);
        McfArea area = Mockito.mock(McfArea.class);
        Mockito.when(image.getArea()).thenReturn(area);
        Mockito.when(area.getZPosition()).thenReturn(300);
        PageImage pageImage = new PageImage(image);
        Assert.assertEquals(300, pageImage.getZPosition());
    }

    @Test
    public void testIsVectorGraphic() {
        McfImage image = Mockito.mock(McfImage.class);
        PageImage pageImage = new PageImage(image);
        Assert.assertFalse(pageImage.isVectorGraphic());
    }

    @Test
    public void testRenderAsBitmapWithoutFilenameReturnsTransparentImage() throws IOException {
        McfImage image = Mockito.mock(McfImage.class);
        McfArea area = Mockito.mock(McfArea.class);
        Mockito.when(image.getArea()).thenReturn(area);
        Mockito.when(area.getWidth()).thenReturn(400f);
        Mockito.when(area.getHeight()).thenReturn(500f);
        Mockito.when(image.getFileName()).thenReturn("");
        PageRenderContext context = new PageRenderContext(254, 1, null, null);
        BufferedImage result = new PageImage(image).renderAsBitmap(context, new Point(), 700, 800);
        Assert.assertEquals(400, result.getWidth());
        Assert.assertEquals(500, result.getHeight());
        Assert.assertEquals(0, result.getRGB(0, 0));
        Assert.assertEquals(0, result.getRGB(200, 250));
    }

    @Test
    public void downsamplingAveragesPixelsInsideTheCutout() throws Exception {
        BufferedImage source = new BufferedImage(40, 32, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < source.getHeight(); y++) {
            for (int x = 0; x < source.getWidth(); x++) {
                boolean insideCutout = x >= 3 && x < 35 && y >= 5 && y < 29;
                Color color = insideCutout ? ((x + y) % 2 == 0 ? Color.RED : Color.BLUE) : Color.GREEN;
                source.setRGB(x, y, color.getRGB());
            }
        }
        ImageIO.write(source, "png", tmp.newFile("source.png"));
        var book = (McfFotobookImpl) McfTestSupport.parse("<fotobook imagedir=\".\"><page><area>"
                + "<position width=\"32\" height=\"24\"/><image filename=\"source.png\">"
                + "<cutout scale=\"1\" left=\"-3\" top=\"-5\"/></image></area></page></fotobook>");
        book.setFile(new File(tmp.getRoot(), "book.mcf"));
        McfImage image = (McfImage) book.getPages().get(0).getAreas().get(0).getContent();

        BufferedImage result = new PageImage(image)
                .renderAsBitmap(new PageRenderContext(63, 1, null, null), new Point(), 0, 0);

        Assert.assertEquals(8, result.getWidth());
        Assert.assertEquals(6, result.getHeight());
        int average = new Color(128, 0, 128).getRGB();
        for (int y = 0; y < result.getHeight(); y++) {
            for (int x = 0; x < result.getWidth(); x++) {
                Assert.assertEquals(average, result.getRGB(x, y));
            }
        }
    }
}
