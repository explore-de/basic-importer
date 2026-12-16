package de.explore.importer.dsx;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.apache.avro.file.DataFileWriter;
import org.apache.avro.specific.SpecificDatumWriter;

import de.explore.ads.avro.generated.AvroTree;
import de.explore.ads.avro.generated.AvroTreeWrapper;

/**
 * The zip layout DSX reads: an outer zip with one zip per tree, each holding
 * one Avro file. A DSX tree has a single top-level object, the thread.
 */
public final class DsxZip
{
	private DsxZip()
	{
	}

	public static byte[] of(AvroTreeWrapper wrapper, String name) throws IOException
	{
		ByteArrayOutputStream outer = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(outer))
		{
			int i = 0;
			for (AvroTree tree : wrapper.getTrees())
			{
				String treeName = name + i++;
				zip.putNextEntry(new ZipEntry(treeName + ".zip"));
				zip.write(zipped(treeName, avro(tree)));
				zip.closeEntry();
			}
		}
		return outer.toByteArray();
	}

	private static byte[] zipped(String name, byte[] content) throws IOException
	{
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(bytes))
		{
			zip.putNextEntry(new ZipEntry(name));
			zip.write(content);
			zip.closeEntry();
		}
		return bytes.toByteArray();
	}

	private static byte[] avro(AvroTree tree) throws IOException
	{
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataFileWriter<AvroTree> writer = new DataFileWriter<>(new SpecificDatumWriter<>(AvroTree.class)))
		{
			writer.create(tree.getSchema(), bytes);
			writer.append(tree);
		}
		return bytes.toByteArray();
	}
}
