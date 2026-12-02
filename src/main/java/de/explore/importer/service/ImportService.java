package de.explore.importer.service;

import java.io.IOException;
import java.util.List;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response.Status;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import de.exentra.explore.plm.avro.MetaAttributesWriter;
import de.exentra.explore.plm.avro.NodeSyncObjectBuilder;
import de.exentra.explore.plm.avro.PartSyncObjectBuilder;
import de.exentra.explore.plm.avro.PartVersionSyncObjectBuilder;
import de.exentra.explore.plm.avro.PartViewSyncObjectBuilder;
import de.exentra.explore.plm.avro.ProjectSyncObjectBuilder;
import de.exentra.explore.plm.avro.TreeWrapperBuilder;
import de.exentra.explore.plm.avro.VariantRuleSyncObjectBuilder;

import de.explore.ads.avro.generated.AvroTreeWrapper;
import de.explore.importer.client.ImporterClient;
import de.explore.importer.client.ImporterClientBuilder;
import de.explore.importer.client.dto.Project;
import de.explore.importer.client.exception.ImporterClientException;
import de.explore.importer.client.kafka.AvroProducerConfig;
import de.explore.importer.config.ImporterConfig;
import de.explore.importer.model.BomItem;
import de.explore.importer.model.BomNode;

import okhttp3.ResponseBody;
import retrofit2.Response;

@ApplicationScoped
public class ImportService
{
	private static final Logger LOG = LoggerFactory.getLogger(ImportService.class);

	private final ImporterClient importerClient;
	private final AvroProducerConfig avroProducerConfig;
	private final ImporterConfig config;

	public ImportService(ImporterConfig config)
	{
		this.config = config;

		ImporterClientBuilder builder = new ImporterClientBuilder();
		builder
			.getFileSrvConfig()
			.host(config.fileservice().url())
			.token(config.fileservice().token());
		builder
			.getPlmSrvConfig()
			.host(config.plm().url())
			.token(config.plm().token());
		importerClient = builder.build();
		avroProducerConfig = new AvroProducerConfig(config.kafka().broker(), config.kafka().topic(), config.avro().url());
	}

	/**
	 * Finds the PLM project (the digital twin) with this name or creates it.
	 */
	public ProjectSyncObjectBuilder getOrCreateProject(String projectName)
	{
		ImporterConfig.Project settings = config.project();
		Project project = new Project(projectName, settings.description(), settings.category(), settings.oem());
		try
		{
			return importerClient.findOrCreateProject(project);
		}
		catch (IOException e)
		{
			LOG.error("Could not find or create project {} in PLM", projectName, e);
			throw new WebApplicationException("PLM is not reachable: " + e.getMessage(), e, Status.BAD_GATEWAY);
		}
	}

	/**
	 * Builds the Avro tree PLM expects: one variant rule (configuration) named
	 * after the twin, and below it the BOM with one part per row.
	 */
	public AvroTreeWrapper createAvroTreeWrapper(List<BomNode> nodes, ProjectSyncObjectBuilder project)
	{
		TreeWrapperBuilder treeWrapperBuilder = importerClient.createTreeWrapperBuilder(project.getProjectUniqueId(), config.project().oem());

		// the variant rule becomes the twin's configuration in Relate, so it
		// carries the twin's name; references are needed in both directions
		VariantRuleSyncObjectBuilder variantRule = treeWrapperBuilder.findOrCreateVariantRule(project.getName());
		treeWrapperBuilder.addReference(variantRule.buildProjectReference(project.getProjectUniqueId()));
		treeWrapperBuilder.addReference(project.buildVariantRuleReferenceWithUniqueId(variantRule));

		for (BomNode bomRoot : nodes)
		{
			processBomNode(bomRoot, null, treeWrapperBuilder);
		}

		return treeWrapperBuilder.build();
	}

	public void sendAvroTreeToPlm(AvroTreeWrapper avroTreeWrapper, ProjectSyncObjectBuilder project)
	{
		try
		{
			importerClient.uploadAvroToPLM(avroTreeWrapper, avroProducerConfig, project.getProjectUniqueId(), project.getName(), config.avro().bucket());
		}
		catch (ImporterClientException e)
		{
			LOG.error("Could not send the BOM of project {} to PLM", project.getName(), e);
			throw new WebApplicationException("Sending the BOM to PLM failed: " + e.getMessage(), e, Status.BAD_GATEWAY);
		}
	}

	/**
	 * Uploads a CAD file to the file service, stored under
	 * {@code <projectName>/<fileName>}.
	 */
	public void uploadToFileService(byte[] content, String fileName, String projectName)
	{
		String[] structure = { projectName, fileName };
		try
		{
			Response<ResponseBody> response = importerClient.uploadFileToFileService(content, fileName, structure, config.fileservice().bucket());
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

	private void processBomNode(BomNode bomNode, NodeSyncObjectBuilder parentNode, TreeWrapperBuilder treeWrapperBuilder)
	{
		BomItem item = bomNode.getItem();

		// a node is a position in the BOM tree; root nodes hang directly
		// under the tree
		NodeSyncObjectBuilder currentNode = parentNode == null
			? treeWrapperBuilder.findOrCreateChildNode(item.getPartId(), item.getPartId(), item.getComponent())
			: parentNode.findOrCreateChildNode(item.getPartId(), item.getPartId(), item.getComponent());

		// the part carries the data of the row; custom attributes use the
		// ADSMETA_ prefix
		PartSyncObjectBuilder partBuilder = treeWrapperBuilder.findOrCreatePart(item.getPartId())
			.description(item.getDescription());
		MetaAttributesWriter.writeAttributeValue(partBuilder, "ADSMETA_Supplier", item.getSupplier());
		MetaAttributesWriter.writeAttributeValue(partBuilder, "ADSMETA_Material", item.getMaterial());

		// node and part are connected via the part view of a part version
		PartVersionSyncObjectBuilder partVersion = partBuilder.findOrCreatePartVersion("v1");
		PartViewSyncObjectBuilder partView = partVersion.findOrCreatePartView();
		treeWrapperBuilder.addReference(partView.buildNodeReference(currentNode));
		treeWrapperBuilder.addReference(currentNode.buildPartViewReference(partView));

		for (BomNode child : bomNode.getChildren())
		{
			processBomNode(child, currentNode, treeWrapperBuilder);
		}
	}
}
