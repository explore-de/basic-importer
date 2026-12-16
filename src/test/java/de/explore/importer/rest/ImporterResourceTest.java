package de.explore.importer.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.quarkus.test.junit.QuarkusTest;

import org.junit.jupiter.api.Test;

@QuarkusTest
class ImporterResourceTest
{
	private static final String HEADER = "Level,Part ID,Component,Description,Quantity,Material,Supplier,Unit Cost,Total Cost,3D Modell\n";

	@Test
	void shouldRejectZipWithoutCsv() throws IOException
	{
		// given
		byte[] zip = zip(Map.of("CAD_TR-001.cad", "solid"));

		// when & then
		given()
			.multiPart("projectName", "train")
			.multiPart("zip", "import.zip", zip, "application/zip")
			.when()
			.post("/import/start")
			.then()
			.statusCode(400)
			.body("status", is(400))
			.body("message", is("The ZIP file contains no CSV file"));
	}

	@Test
	void shouldRejectCsvWithInvalidNumber() throws IOException
	{
		// given
		byte[] zip = zip(Map.of("bom.csv", HEADER + "1,TR-001,Zug,Zug,one,Steel,Supplier,0,0,\n"));

		// when & then
		given()
			.multiPart("projectName", "train")
			.multiPart("zip", "import.zip", zip, "application/zip")
			.when()
			.post("/import/start")
			.then()
			.statusCode(400)
			.body("message", containsString("Invalid number in CSV line 1"));
	}

	@Test
	void shouldRejectMissingProjectName() throws IOException
	{
		// given
		byte[] zip = zip(Map.of("bom.csv", HEADER));

		// when & then
		given()
			.multiPart("zip", "import.zip", zip, "application/zip")
			.when()
			.post("/import/start")
			.then()
			.statusCode(400)
			.body("message", is("projectName is missing"));
	}

	@Test
	void shouldRejectRequirementWithoutId()
	{
		// given
		String csv = "ID,Title,Description\n,Bremsweg,Kurz\n";

		// when & then
		given()
			.multiPart("projectName", "train")
			.multiPart("csv", "requirements.csv", csv.getBytes(StandardCharsets.UTF_8), "text/csv")
			.when()
			.post("/import/requirements")
			.then()
			.statusCode(400)
			.body("message", is("Requirement in CSV line 1 has no ID"));
	}

	@Test
	void shouldRejectDuplicateRequirementIds()
	{
		// given
		String csv = "ID,Title,Description\nREQ-001,A,a\nREQ-001,B,b\n";

		// when & then
		given()
			.multiPart("projectName", "train")
			.multiPart("csv", "requirements.csv", csv.getBytes(StandardCharsets.UTF_8), "text/csv")
			.when()
			.post("/import/requirements")
			.then()
			.statusCode(400)
			.body("message", is("Requirement ID REQ-001 appears more than once"));
	}

	@Test
	void shouldRejectRequirementsWithoutProjectName()
	{
		// given
		String csv = "ID,Title,Description\n";

		// when & then
		given()
			.multiPart("csv", "requirements.csv", csv.getBytes(StandardCharsets.UTF_8), "text/csv")
			.when()
			.post("/import/requirements")
			.then()
			.statusCode(400)
			.body("message", is("projectName is missing"));
	}

	@Test
	void shouldRejectProjectNameWithoutLetterOrDigit() throws IOException
	{
		// given
		byte[] zip = zip(Map.of("bom.csv", HEADER));

		// when & then
		given()
			.multiPart("projectName", "???")
			.multiPart("zip", "import.zip", zip, "application/zip")
			.when()
			.post("/import/start")
			.then()
			.statusCode(400)
			.body("message", containsString("contains no letter or digit"));
	}

	@Test
	void shouldAnswerBadGatewayWhenFileServiceIsDown() throws IOException
	{
		// given: no file service runs on the test port
		byte[] zip = zip(Map.of("bom.csv", HEADER + "1,TR-001,Zug,Zug,1,Steel,Supplier,0,0,TR-001.cad\n", "TR-001.cad", "solid"));

		// when & then
		given()
			.multiPart("projectName", "train")
			.multiPart("zip", "import.zip", zip, "application/zip")
			.when()
			.post("/import/start")
			.then()
			.statusCode(502)
			.body("message", containsString("TR-001.cad"));
	}

	private static byte[] zip(Map<String, String> files) throws IOException
	{
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(bytes))
		{
			for (Map.Entry<String, String> file : files.entrySet())
			{
				zip.putNextEntry(new ZipEntry(file.getKey()));
				zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
				zip.closeEntry();
			}
		}
		return bytes.toByteArray();
	}
}
