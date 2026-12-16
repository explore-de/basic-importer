package de.explore.importer.dsx;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.apache.avro.file.DataFileReader;
import org.apache.avro.file.SeekableByteArrayInput;
import org.apache.avro.specific.SpecificDatumReader;
import org.junit.jupiter.api.Test;

import de.explore.ads.avro.generated.AvroTree;
import de.explore.importer.model.BomItem;
import de.explore.importer.model.BomNode;

class DsxZipTest
{
	@Test
	void shouldNestTheAvroTreeInAZipInAZip() throws IOException
	{
		// given
		BomNode train = new BomNode(new BomItem(1, "TR-001", "Zug", "", 1, "", "", 0, 0, ""));

		// when
		byte[] zip = DsxZip.of(DsxTreeBuilder.build(List.of(train), "train", "Train", "import/train"), "train");

		// then
		AvroTree tree;
		try (ZipInputStream outer = new ZipInputStream(new ByteArrayInputStream(zip)))
		{
			ZipEntry entry = outer.getNextEntry();
			assertThat(entry.getName(), is("train0.zip"));
			try (ZipInputStream inner = new ZipInputStream(new ByteArrayInputStream(outer.readAllBytes())))
			{
				assertThat(inner.getNextEntry().getName(), is("train0"));
				try (DataFileReader<AvroTree> reader = new DataFileReader<>(new SeekableByteArrayInput(inner.readAllBytes()),
					new SpecificDatumReader<>(AvroTree.class)))
				{
					tree = reader.next();
				}
			}
		}
		assertThat(tree.getSyncObjects().getFirst().getName(), is("train"));
		assertThat(tree.getSyncObjects().getFirst().getChildren().getFirst().getName(), is("Zug"));
	}
}
