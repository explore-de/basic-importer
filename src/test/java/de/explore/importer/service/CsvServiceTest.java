package de.explore.importer.service;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.emptyIterable;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import jakarta.inject.Inject;

import io.quarkus.test.junit.QuarkusTest;

import org.junit.jupiter.api.Test;

import de.explore.importer.model.BomNode;
import de.explore.importer.model.RequirementRow;

@QuarkusTest
class CsvServiceTest
{
	@Inject
	CsvService csvService;

	@Test
	void shouldParseCSV()
	{
		try (InputStream inputStream = getClass().getClassLoader().getResourceAsStream("train-bom.csv"))
		{
			byte[] csvBytes = inputStream.readAllBytes();
			List<BomNode> bomNodes = csvService.parseCSV(csvBytes);

			assertThat(bomNodes, is(not(emptyIterable())));
			assertThat(bomNodes.size(), is(1));

			BomNode bomNode = bomNodes.getFirst();
			assertThat(bomNode, is(notNullValue()));
			assertThat(bomNode.getChildren(), is(not(emptyIterable())));
		}
		catch (IOException e)
		{
			fail(e);
		}
	}

	@Test
	void shouldParseRequirements() throws IOException
	{
		// given
		byte[] csvBytes;
		try (InputStream inputStream = getClass().getClassLoader().getResourceAsStream("train-requirements.csv"))
		{
			csvBytes = inputStream.readAllBytes();
		}

		// when
		List<RequirementRow> rows = csvService.parseRequirements(csvBytes);

		// then
		assertThat(rows.size(), is(8));
		assertThat(rows.getFirst(), is(new RequirementRow("REQ-001", "Höchstgeschwindigkeit", "Der Zug muss eine Höchstgeschwindigkeit von 160 km/h erreichen.")));
	}
}
