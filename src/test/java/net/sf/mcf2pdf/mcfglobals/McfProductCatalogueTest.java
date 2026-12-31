package net.sf.mcf2pdf.mcfglobals;

import net.sf.mcf2pdf.mcfglobals.*;
import net.sf.mcf2pdf.mcfglobals.impl.McfProductCatalogueImpl;
import org.junit.Before;
import org.junit.Ignore;
import org.junit.Test;
import org.mockito.Mockito;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.xml.parsers.SAXParser;
import org.xml.sax.SAXException;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class McfProductCatalogueTest {

    private McfProductCatalogue mcfProductCatalogue;
    private InputStream inputStream;

    private String xmlprev6 =  "<fotobookdefinitions>" +
            "  <album safetymargin=\"aaa\">" +
            "    <usablesize width=\"10\" height=\"20\" />" +
            "    <spines>" +
            "      <spine pages=\"30\" width=\"40\" />" +
            "    </spines>" +
            "  </album>" +
            "</fotobookdefinitions>";

    private String xmlV6 =  "<?xml version=\"1.0\" encoding=\"UTF-8\"?><description>" +
            "  <product safetymargin=\"10\" bleedmargin=\"20\" normalpagehorizontalclamp=\"30\" coverextrahorizontal=\"40\" coverextravertical=\"50\" bleedmargincover=\"60\">" +
            "    <usablesize width=\"70\" height=\"80\" />" +
            "    <spines>" +
            "      <spine pages=\"90\" width=\"100\" />" +
            "    </spines>" +
            "  </product>" +
            "</description>";

    @Before
    public void setUp() {
         mcfProductCatalogue = Mockito.mock(McfProductCatalogue.class);
        //inputStream = getClass().getClassLoader().getResourceAsStream("testfotobookV6.xml");
        //inputStream = new ByteArrayInputStream("test data".getBytes());
    }

    @Test
    public void testReadPreV6() throws IOException, SAXException {
       // when(mcfProductCatalogue.read(inputStream, McfProductCatalogue.CatalogueVersion.V6)).thenReturn(mcfProductCatalogue);
        inputStream = new ByteArrayInputStream(xmlprev6.getBytes());
        McfProductCatalogue result = McfProductCatalogue.read(inputStream, McfProductCatalogue.CatalogueVersion.PRE_V6);
        assertFalse(result.isEmpty());
    }

    @Test
    public void testReadPV6() throws IOException, SAXException {
        inputStream = new ByteArrayInputStream(xmlV6.getBytes());
        McfProductCatalogue result = McfProductCatalogue.read(inputStream, McfProductCatalogue.CatalogueVersion.V6);
        assertFalse(result.isEmpty());
    }

    @Test
    public void testGetAlbumType() {
        String name = "testName";
        McfAlbumType mcfAlbumType = Mockito.mock(McfAlbumType.class);
        when(mcfProductCatalogue.getAlbumType(name)).thenReturn(mcfAlbumType);
        McfAlbumType result = mcfProductCatalogue.getAlbumType(name);
        assertEquals(mcfAlbumType, result);
    }

    @Test
    public void testIsEmpty() {
        when(mcfProductCatalogue.isEmpty()).thenReturn(true);
        boolean result = mcfProductCatalogue.isEmpty();
        assertTrue(result);
    }

    @Test
    public void fillsOnlyMissingBindingMetadataForTheSameProduct() throws Exception {
        McfProductCatalogue active = readProducts("""
                <product name="ALB29" binding="booklet" coverextrahorizontal="0">
                  <usablesize width="2050" height="2050"/>
                  <spines><spine pages="26" width="0"/></spines>
                </product>
                <product name="ALB72" binding="hardcover" pageBinding="layflat">
                  <surroundings><surrounding type="photopaperbook" pageType="FullCover, NormalPage"/></surroundings>
                </product>
                <product name="ALB15" binding="hardcover" pageBinding="glue">
                  <surroundings><surrounding type="book" pageType="FullCover, NormalPage" hasbindingshade="true"/></surroundings>
                </product>
                """);
        McfProductCatalogue legacy = readProducts("""
                <product name="ALB29" binding="booklet" pageBinding="stapled" coverextrahorizontal="40">
                  <usablesize width="2100" height="2100"/>
                  <spines><spine pages="26" width="9"/><spine pages="34" width="0"/><spine pages="42"/></spines>
                </product>
                <product name="ALB72" binding="hardcover" pageBinding="glue" coverextrahorizontal="40"/>
                <product name="ALB15" binding="booklet" coverextrahorizontal="0"/>
                <product name="ALB72_old" binding="hardcover" coverextrahorizontal="40"/>
                """);

        active.fillBindingMetadataFrom(legacy);

        McfAlbumType booklet = active.getAlbumType("ALB29");
        assertEquals("booklet", booklet.getBinding());
        assertEquals("stapled", booklet.getPageBinding());
        assertEquals(0, booklet.getDeclaredCoverExtraHorizontal().getAsInt());
        assertEquals(0, booklet.getDeclaredSpineWidth(26).getAsInt());
        assertEquals(0, booklet.getDeclaredSpineWidth(34).getAsInt());
        assertTrue(booklet.getDeclaredSpineWidth(42).isEmpty());
        assertEquals(2050, booklet.getUsableWidth());
        assertEquals("layflat", active.getAlbumType("ALB72").getPageBinding());
        assertTrue(active.getAlbumType("ALB72").hasUnshadedPhotoPaperSurrounding());
        assertFalse(active.getAlbumType("ALB15").hasUnshadedPhotoPaperSurrounding());
        assertTrue(active.getAlbumType("ALB72").getDeclaredCoverExtraHorizontal().isEmpty());
        assertTrue(active.getAlbumType("ALB15").getDeclaredCoverExtraHorizontal().isEmpty());
        assertNull(active.getAlbumType("ALB72_old"));
    }

    @Test
    public void fillsMissingBleedFromLegacyButKeepsDeclaredBleed() throws Exception {
        McfProductCatalogue active = readProducts("""
                <product name="ALB29" binding="booklet"><usablesize width="2050" height="2050"/></product>
                <product name="ALB15" binding="hardcover" bleedmargin="0" bleedmargincover="120"/>
                """);
        McfProductCatalogue legacy = readProducts("""
                <product name="ALB29" binding="booklet" bleedmargin="50" bleedmargincover="50"/>
                <product name="ALB15" binding="hardcover" bleedmargin="50" bleedmargincover="50"/>
                """);

        active.fillBindingMetadataFrom(legacy);

        assertEquals(50, active.getAlbumType("ALB29").getBleedMargin());
        assertEquals(50, active.getAlbumType("ALB29").getBleedMarginCover());
        assertEquals(0, active.getAlbumType("ALB15").getBleedMargin());
        assertEquals(120, active.getAlbumType("ALB15").getBleedMarginCover());
    }

    @Test
    public void readsProductClassAndProductionNumbering() throws Exception {
        McfProductCatalogue catalogue = readProducts("""
                <product name="EC201S10" class="card" binding="calendar_simplex">
                  <productionnumbering> 2, 1 </productionnumbering>
                </product>
                <product name="PLC53" class="playing_card" binding="calendar_simplex"/>
                <product name="CUP14" class="simple_gift" binding="calendar_simplex"/>
                <product name="CPZ2" class="puzzle" binding="calendar_simplex"/>
                <product name="ALB29" class="book" binding="booklet"/>
                <product name="BAD" class="card"><productionnumbering>2,x</productionnumbering></product>
                """);

        McfAlbumType card = catalogue.getAlbumType("EC201S10");
        assertEquals("card", card.getProductClass());
        assertEquals(List.of(2, 1), card.getProductionNumbering());
        assertTrue(card.isSinglePageProduct());
        assertTrue(catalogue.getAlbumType("PLC53").isSinglePageProduct());
        assertTrue(catalogue.getAlbumType("PLC53").getProductionNumbering().isEmpty());
        assertTrue(catalogue.getAlbumType("CUP14").isSinglePageProduct());
        assertTrue(catalogue.getAlbumType("CPZ2").isSinglePageProduct());
        assertFalse(catalogue.getAlbumType("ALB29").isSinglePageProduct());
        assertTrue(catalogue.getAlbumType("BAD").getProductionNumbering().isEmpty());
    }

    @Test
    public void fillsMissingProductClassFromLegacy() throws Exception {
        McfProductCatalogue active = readProducts("""
                <product name="EC251C5" binding="calendar_simplex"/>
                <product name="PLC53" class="playing_card" binding="calendar_simplex"/>
                """);
        McfProductCatalogue legacy = readProducts("""
                <product name="EC251C5" class="card" binding="calendar_simplex"><productionnumbering>2,1</productionnumbering></product>
                <product name="PLC53" class="card" binding="calendar_simplex"/>
                """);

        active.fillBindingMetadataFrom(legacy);

        assertEquals("card", active.getAlbumType("EC251C5").getProductClass());
        assertEquals(List.of(2, 1), active.getAlbumType("EC251C5").getProductionNumbering());
        assertEquals("playing_card", active.getAlbumType("PLC53").getProductClass());
    }

    private static McfProductCatalogue readProducts(String body) throws IOException, SAXException {
        byte[] xml = ("<description>" + body + "</description>").getBytes(StandardCharsets.UTF_8);
        return McfProductCatalogue.read(new ByteArrayInputStream(xml), McfProductCatalogue.CatalogueVersion.V6);
    }


}
