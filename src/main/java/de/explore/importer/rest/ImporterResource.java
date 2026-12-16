package de.explore.importer.rest;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;

import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.SecurityContext;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import de.explore.ads.avro.generated.AvroTreeWrapper;
import de.explore.importer.dsx.DsxThreadKey;
import de.explore.importer.dto.ImportResult;
import de.explore.importer.dto.RequirementImportMultipartDTO;
import de.explore.importer.dto.RequirementImportResult;
import de.explore.importer.dto.StartImportMultipartDTO;
import de.explore.importer.model.BomNode;
import de.explore.importer.model.RequirementRow;
import de.explore.importer.service.CsvService;
import de.explore.importer.service.ImportService;
import de.explore.importer.service.RequirementImportService;
import de.explore.importer.service.ZipService;

@Path("/import")
public class ImporterResource
{
	private static final Logger LOG = LoggerFactory.getLogger(ImporterResource.class);

	@Inject
	ImportService importService;

	@Inject
	ZipService zipService;

	@Inject
	CsvService csvService;

	@Inject
	RequirementImportService requirementImportService;

	/**
	 * Imports a ZIP with one BOM CSV and any number of {@code .cad} files into
	 * the DSX digital thread named after {@code projectName}.
	 */
	@POST
	@Path("/start")
	@Consumes(MediaType.MULTIPART_FORM_DATA)
	@Produces(MediaType.APPLICATION_JSON)
	public ImportResult startImport(StartImportMultipartDTO request, @Context SecurityContext security)
	{
		String projectName = requireProjectName(request.getProjectName());
		String threadKey = threadKey(projectName);
		LOG.info("Starting import of {} into thread {}", projectName, threadKey);

		// 1. read the input first, so a broken upload never reaches DSX
		Map<String, byte[]> files = zipService.extractZipFileFromInputStream(request.getZipFile());
		String csvName = files.keySet().stream()
			.filter(name -> name.toLowerCase().endsWith(".csv"))
			.findFirst()
			.orElseThrow(() -> new BadRequestException("The ZIP file contains no CSV file"));
		List<BomNode> bom = csvService.parseCSV(files.get(csvName));
		int bomItemCount = bom.stream().mapToInt(BomNode::size).sum();
		LOG.info("Read {} BOM items from {}", bomItemCount, csvName);

		// 2. upload the CAD files first, so the thread never points to a
		// missing file
		List<String> cadFiles = files.keySet().stream()
			.filter(name -> name.trim().toLowerCase().endsWith(".cad"))
			.sorted()
			.toList();
		cadFiles.forEach(name -> importService.uploadToFileService(files.get(name), name, threadKey));

		// 3. send the BOM to DSX as a digital thread
		AvroTreeWrapper tree = importService.createAvroTreeWrapper(bom, threadKey, projectName);
		importService.sendAvroTreeToDsx(tree, threadKey, user(security));
		LOG.info("Sent {} to DSX as thread {}, uploaded {} CAD files", projectName, threadKey, cadFiles.size());

		return new ImportResult(projectName, threadKey, bomItemCount, cadFiles);
	}

	/**
	 * Imports a requirements CSV into Relate and hangs the requirements under
	 * the configuration of the digital twin {@code projectName}. Twin and
	 * configuration (a variant rule of the same name) are created in the
	 * Digital Twin Modeller.
	 */
	@POST
	@Path("/requirements")
	@Consumes(MediaType.MULTIPART_FORM_DATA)
	@Produces(MediaType.APPLICATION_JSON)
	public RequirementImportResult importRequirements(RequirementImportMultipartDTO request)
	{
		String projectName = requireProjectName(request.getProjectName());
		List<RequirementRow> rows = csvService.parseRequirements(readAll(request.getCsvFile()));
		LOG.info("Importing {} requirements into {}", rows.size(), projectName);
		return requirementImportService.importRequirements(projectName, rows);
	}

	private static String requireProjectName(String projectName)
	{
		if (projectName == null || projectName.isBlank())
		{
			throw new BadRequestException("projectName is missing");
		}
		return projectName.trim();
	}

	private static String threadKey(String projectName)
	{
		try
		{
			return DsxThreadKey.of(projectName);
		}
		catch (IllegalArgumentException e)
		{
			throw new BadRequestException(e.getMessage(), e);
		}
	}

	/**
	 * The {@code sub} of the caller (see {@code quarkus.oidc.token.principal-claim});
	 * none without login, e.g. in dev mode.
	 */
	private static String user(SecurityContext security)
	{
		return security.getUserPrincipal() == null ? null : security.getUserPrincipal().getName();
	}

	private static byte[] readAll(InputStream file)
	{
		if (file == null)
		{
			throw new BadRequestException("The file is missing");
		}
		try (file)
		{
			return file.readAllBytes();
		}
		catch (IOException e)
		{
			throw new BadRequestException("The file could not be read", e);
		}
	}
}
