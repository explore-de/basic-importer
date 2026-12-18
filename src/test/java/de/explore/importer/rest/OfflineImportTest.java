package de.explore.importer.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;

import org.junit.jupiter.api.Test;

@QuarkusTest
@TestProfile(OfflineProfile.class)
class OfflineImportTest
{
	private static final String HEADER = "Level,Part ID,Component,Description,Quantity,Material,Supplier,Unit Cost,Total Cost,3D Modell\n";

	@Test
	void shouldImportWithoutExploreInstance() throws IOException
	{
		// given: nothing runs on the configured file service, Kafka or registry
		byte[] zip = ImporterResourceTest.zip(Map.of("bom.csv", HEADER + "1,TR-001,Zug,Zug,1,Steel,Supplier,0,0,TR-001.cad\n", "TR-001.cad", "solid"));

		// when
		given()
			.multiPart("projectName", "Offline Train")
			.multiPart("zip", "import.zip", zip, "application/zip")
			.when()
			.post("/import/start")
			.then()
			.statusCode(200)
			.body("threadKey", is("offline-train"));

		// then
		Path directory = Path.of(OfflineProfile.DIRECTORY);
		assertThat(Files.readString(directory.resolve("import/offline-train/TR-001.cad")), is("solid"));
		try (Stream<Path> trees = Files.list(directory.resolve("avro-bucket")))
		{
			List<String> names = trees.map(path -> path.getFileName().toString()).filter(name -> name.startsWith("offline-train-")).toList();
			assertThat(names, hasSize(1));
		}
	}

	@Test
	void shouldImportRequirementsWithoutRelate()
	{
		// given
		String csv = "ID,Title,Description\nREQ-001,Bremsweg,Kurz\nREQ-002,Gewicht,Leicht\n";

		// when & then
		given()
			.multiPart("projectName", "train")
			.multiPart("csv", "requirements.csv", csv.getBytes(), "text/csv")
			.when()
			.post("/import/requirements")
			.then()
			.statusCode(200)
			.body("created", is(2))
			.body("updated", is(0));
	}

	@Test
	void shouldStillRejectBrokenInput() throws IOException
	{
		// given
		byte[] zip = ImporterResourceTest.zip(Map.of("TR-001.cad", "solid"));

		// when & then
		given()
			.multiPart("projectName", "train")
			.multiPart("zip", "import.zip", zip, "application/zip")
			.when()
			.post("/import/start")
			.then()
			.statusCode(400)
			.body("message", is("The ZIP file contains no CSV file"));
	}
}
