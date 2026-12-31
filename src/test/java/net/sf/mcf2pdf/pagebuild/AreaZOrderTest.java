package net.sf.mcf2pdf.pagebuild;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

import org.junit.Test;

import net.sf.mcf2pdf.mcfelements.FotobookBuilder;
import net.sf.mcf2pdf.mcfelements.McfArea;
import net.sf.mcf2pdf.mcfelements.McfFotobook;

public class AreaZOrderTest {

	private static List<? extends McfArea> readAreas(String areas) throws Exception {
		File mcf = File.createTempFile("zorder", ".mcf");
		mcf.deleteOnExit();
		Files.writeString(mcf.toPath(), """
				<?xml version="1.0" encoding="UTF-8"?>
				<fotobook productname="CUP14" version="4.0">
				  <page pagenr="1" rotation="0" type="normalpage">
				    <bundlesize height="800" width="1800"/>
				""" + areas + """
				  </page>
				</fotobook>
				""", StandardCharsets.UTF_8);
		McfFotobook book = new FotobookBuilder().readFotobook(mcf);
		return book.getPages().get(0).getAreas();
	}

	private static String area(String type, String z) {
		return "<area areatype=\"" + type + "\"><position height=\"10\" left=\"0\" rotation=\"0\" top=\"0\" width=\"10\" zposition=\""
				+ z + "\"/></area>\n";
	}

	@Test
	public void readsTheStoredZPosition() throws Exception {
		List<? extends McfArea> areas = readAreas(area("imagearea", "7010") + area("textarea", "7000.4"));
		assertEquals(7010, areas.get(0).getZPosition());
		assertEquals(7000, areas.get(1).getZPosition());
	}

	@Test
	public void textStaysAboveTemplatePhotosAndCliparts() throws Exception {
		// as stored by a CEWE 8 design template: the text first, photos and an oval above it
		List<? extends McfArea> areas = readAreas(area("textarea", "7000") + area("imagearea", "7010")
				+ area("imagearea", "7020") + area("svgarea", "7140") + area("clipartarea", "7141"));
		Map<McfArea, Integer> z = AreaZOrder.normalize(areas);
		assertEquals(Integer.valueOf(100), z.get(areas.get(1)));
		assertEquals(Integer.valueOf(101), z.get(areas.get(2)));
		assertEquals(Integer.valueOf(102), z.get(areas.get(3)));
		assertEquals(Integer.valueOf(103), z.get(areas.get(4)));
		assertEquals(Integer.valueOf(7000), z.get(areas.get(0)));
	}

	@Test
	public void keepsTheStoredOrderWithinAGroupAndDocumentOrderForTies() throws Exception {
		List<? extends McfArea> areas = readAreas(area("clipartarea", "300") + area("imagearea", "120")
				+ area("textarea", "50") + area("imagearea", "120") + area("calendariumarea", "5"));
		Map<McfArea, Integer> z = AreaZOrder.normalize(areas);
		assertEquals(Integer.valueOf(100), z.get(areas.get(1)));
		assertEquals(Integer.valueOf(101), z.get(areas.get(3)));
		assertEquals(Integer.valueOf(102), z.get(areas.get(0)));
		assertEquals(Integer.valueOf(800), z.get(areas.get(4)));
		assertEquals(Integer.valueOf(7000), z.get(areas.get(2)));
	}
}
