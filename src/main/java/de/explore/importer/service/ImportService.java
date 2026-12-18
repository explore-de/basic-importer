package de.explore.importer.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response.Status;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import de.explore.ads.avro.generated.AvroTreeWrapper;
import de.explore.ads.avro.generated.ZipImport;
import de.explore.importer.client.ImporterClient;
import de.explore.importer.client.ImporterClientBuilder;
import de.explore.importer.client.exception.ImporterClientException;
import de.explore.importer.client.kafka.AvroProducer;
import de.explore.importer.client.kafka.AvroProducerConfig;
import de.explore.importer.config.ImporterConfig;
import de.explore.importer.dsx.DsxTreeBuilder;
import de.explore.importer.dsx.DsxZip;
import de.explore.importer.model.BomNode;

import okhttp3.ResponseBody;
import retrofit2.Response;

/**
 * Delivers a BOM to DSX the way every explore importer does: the tree goes as
 * a zip into the file service, and a {@link ZipImport} message on DSX's Kafka
 * topic tells DSX to fetch and import it. DSX imports asynchronously; the
 * thread shows up a few seconds later.
 */
@ApplicationScoped
public class ImportService
{
	private static final Logger LOG = LoggerFactory.getLogger(ImportService.class);

	private final ImporterClient importerClient;
	private final AvroProducer avroProducer;
	private final ImporterConfig config;

	public ImportService(ImporterConfig config)
	{
		this.config = config;

		ImporterClientBuilder builder = new ImporterClientBuilder();
		if (config.offline().enabled())
		{
			// no explore instance: uploads go to a local directory, the Kafka
			// message is only logged
			LOG.warn("OFFLINE mode: nothing is sent to the file service or Kafka, files are written to {}", config.offline().directory());
			importerClient = builder.offline(Path.of(config.offline().directory())).build();
			avroProducer = AvroProducer.offline(config.dsx().topic());
			return;
		}
		builder
			.getFileSrvConfig()
			.host(config.fileservice().url())
			.token(config.fileservice().token());
		importerClient = builder.build();
		avroProducer = new AvroProducer(new AvroProducerConfig(config.kafka().broker(), config.dsx().topic(), config.avro().url()));
	}

	/**
	 * Builds the thread DSX imports from the BOM. The CAD files are expected
	 * where {@link #uploadToFileService} puts them.
	 */
	public AvroTreeWrapper createAvroTreeWrapper(List<BomNode> bom, String threadKey, String displayName)
	{
		return DsxTreeBuilder.build(bom, threadKey, displayName, config.fileservice().bucket() + "/" + threadKey);
	}

	/**
	 * Uploads the tree as zip to the file service and asks DSX to import it
	 * into the thread {@code threadKey}. A missing thread is created.
	 *
	 * @param user
	 *            the {@code sub} of the user who started the import, or null;
	 *            DSX makes this user the owner of a thread the import creates
	 */
	public void sendAvroTreeToDsx(AvroTreeWrapper tree, String threadKey, String user)
	{
		String fileName = threadKey + "-" + System.currentTimeMillis() + ".zip";
		// DSX only accepts <bucket>/<file name>, no folders
		upload(zip(tree, threadKey), fileName, new String[] { fileName }, config.avro().bucket());
		try
		{
			avroProducer.publishZipImport(zipImport(threadKey, config.avro().bucket() + "/" + fileName, user));
		}
		catch (RuntimeException e)
		{
			// a KafkaException, or an error of the schema registry
			LOG.error("Could not send the BOM of thread {} to DSX", threadKey, e);
			throw new WebApplicationException("Sending the BOM to DSX failed: " + e.getMessage(), e, Status.BAD_GATEWAY);
		}
	}

	/**
	 * The message that tells DSX to import the zip {@code file}
	 * ({@code <bucket>/<file name>}) into the thread {@code threadKey}.
	 */
	static ZipImport zipImport(String threadKey, String file, String user)
	{
		return ZipImport.newBuilder()
			.setProjectUid(threadKey)
			.setFilename(file)
			.setLrtId("")
			.setUserIdentifiers(user == null ? new ArrayList<>() : new ArrayList<>(List.of(user)))
			.build();
	}

	private static byte[] zip(AvroTreeWrapper tree, String threadKey)
	{
		try
		{
			return DsxZip.of(tree, threadKey);
		}
		catch (IOException e)
		{
			throw new UncheckedIOException("Zipping the tree of thread " + threadKey + " failed", e);
		}
	}

	/**
	 * Uploads a CAD file to the file service, stored under
	 * {@code <bucket>/<threadKey>/<fileName>}.
	 */
	public void uploadToFileService(byte[] content, String fileName, String threadKey)
	{
		upload(content, fileName, new String[] { threadKey, fileName }, config.fileservice().bucket());
	}

	private void upload(byte[] content, String fileName, String[] path, String bucket)
	{
		try
		{
			Response<ResponseBody> response = importerClient.uploadFileToFileService(content, fileName, path, bucket);
			if (!response.isSuccessful())
			{
				throw new WebApplicationException("File service rejected " + fileName + " with HTTP " + response.code(), Status.BAD_GATEWAY);
			}
		}
		catch (ImporterClientException e)
		{
			LOG.error("Could not upload {} to the file service", fileName, e);
			throw new WebApplicationException("Uploading " + fileName + " failed: " + e.getMessage(), e, Status.BAD_GATEWAY);
		}
	}
}
