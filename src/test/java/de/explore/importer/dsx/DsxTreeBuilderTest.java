package de.explore.importer.dsx;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasEntry;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import org.junit.jupiter.api.Test;

import de.explore.ads.avro.generated.AvroSyncObject;
import de.explore.ads.avro.generated.AvroTreeWrapper;
import de.explore.importer.model.BomItem;
import de.explore.importer.model.BomNode;
import de.explore.importer.service.CsvService;

class DsxTreeBuilderTest
{
	private static final String CAD_FOLDER = "import/train";

	@Test
	void shouldWrapTheBomIntoOneThread()
	{
		// given
		List<BomNode> bom = List.of(node("TR-001", "Zug", "CAD_TR-001.cad"));

		// when
		AvroTreeWrapper tree = DsxTreeBuilder.build(bom, "train", "Train 2030", CAD_FOLDER);

		// then
		AvroSyncObject thread = tree.getTrees().getFirst().getSyncObjects().getFirst();
		assertThat(tree.getTrees().size(), is(1));
		assertThat(thread.getType(), is(DsxTreeBuilder.DIGITAL_THREAD));
		assertThat(thread.getName(), is("train"));
		assertThat(thread.getAttributes(), hasEntry("displayName", "Train 2030"));
		assertThat(thread.getChildren().getFirst().getName(), is("Zug"));
	}

	@Test
	void shouldPutTheComponentDataOntoThePart()
	{
		// given
		List<BomNode> bom = List.of(node("TR-001", "Zug", "CAD_TR-001.cad"));

		// when
		AvroSyncObject node = topNode(DsxTreeBuilder.build(bom, "train", "Train", CAD_FOLDER));

		// then
		AvroSyncObject part = node.getChildren().getFirst();
		assertThat(node.getType(), is(DsxTreeBuilder.THREAD_NODE));
		assertThat(node.getAttributes(), hasEntry("quantity", "2"));
		assertThat(part.getType(), is(DsxTreeBuilder.PART));
		assertThat(part.getAttributes(), hasEntry("number", "TR-001"));
		assertThat(part.getAttributes(), hasEntry("supplier", "DeutscheZug GmbH"));
		assertThat(part.getAttributes(), hasEntry("unitCost", "500000"));
		assertThat(part.getAttributes(), hasEntry("filename", "CAD_TR-001.cad"));
		assertThat(part.getAttributes(), hasEntry("fileUrn", "import/train/CAD_TR-001.cad"));
		assertThat(part.getAttributes(), not(hasKey("version")));
	}

	@Test
	void shouldLeaveOutEmptyValues()
	{
		// given
		List<BomNode> bom = List.of(node("TR-001", "Zug", ""));

		// when
		AvroSyncObject part = topNode(DsxTreeBuilder.build(bom, "train", "Train", CAD_FOLDER)).getChildren().getFirst();

		// then
		assertThat(part.getAttributes(), not(hasKey("fileUrn")));
		assertThat(part.getAttributes(), not(hasKey("filename")));
	}

	@Test
	void shouldNumberSiblingsWithTheSameName()
	{
		// given
		BomNode wagon = node("WG-001", "Wagen", null);
		wagon.addChild(node("WG-001-01", "Tür", null));
		wagon.addChild(node("WG-001-02", "Tür", null));
		wagon.addChild(node("WG-001-03", "Seitenwand/links", null));

		// when
		AvroSyncObject node = topNode(DsxTreeBuilder.build(List.of(wagon), "train", "Train", CAD_FOLDER));

		// then
		List<String> names = node.getChildren().stream().map(AvroSyncObject::getName).toList();
		assertThat(names, contains("Tür", "Tür #2", "Seitenwand-links", "WG-001"));
	}

	@Test
	void shouldBuildTheTrainExample() throws IOException
	{
		// given
		List<BomNode> bom;
		try (InputStream csv = getClass().getClassLoader().getResourceAsStream("train-bom.csv"))
		{
			bom = new CsvService().parseCSV(csv.readAllBytes());
		}

		// when
		AvroTreeWrapper tree = DsxTreeBuilder.build(bom, "train", "Train", CAD_FOLDER);

		// then
		assertThat(countNodes(tree.getTrees().getFirst().getSyncObjects().getFirst()) - 1, is(bom.getFirst().size()));
	}

	private static AvroSyncObject topNode(AvroTreeWrapper tree)
	{
		return tree.getTrees().getFirst().getSyncObjects().getFirst().getChildren().getFirst();
	}

	private static int countNodes(AvroSyncObject object)
	{
		if (object.getType() == DsxTreeBuilder.PART)
		{
			return 0;
		}
		List<AvroSyncObject> children = object.getChildren() == null ? List.of() : object.getChildren();
		return 1 + children.stream().mapToInt(DsxTreeBuilderTest::countNodes).sum();
	}

	private static BomNode node(String partId, String component, String file)
	{
		return new BomNode(new BomItem(1, partId, component, "Beschreibung", 2, "Steel", "DeutscheZug GmbH", 500000.0, 1000000.0, file));
	}
}
