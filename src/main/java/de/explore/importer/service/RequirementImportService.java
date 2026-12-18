package de.explore.importer.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response.Status;

import io.quarkus.oidc.client.OidcClientException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import de.explore.importer.config.ImporterConfig;
import de.explore.importer.dto.RequirementImportResult;
import de.explore.importer.model.RequirementRow;
import de.explore.importer.relate.RelateTokenClient;
import de.explore.microrelate.client.repository.DigitalTwinRepository;
import de.explore.microrelate.client.repository.DomainEdgeRepository;
import de.explore.microrelate.client.repository.RequirementRepository;
import de.explore.microrelate.client.repository.RequirementStructureRepository;
import de.explore.microrelate.model.DomainEdgeInput;
import de.explore.microrelate.model.GetQueryParameters;
import de.explore.microrelate.pojo.DigitalTwin;
import de.explore.microrelate.pojo.DomainEdgePojo;
import de.explore.microrelate.pojo.DomainVertexPojo;
import de.explore.microrelate.pojo.Requirement;
import de.explore.microrelate.pojo.RequirementStructure;
import de.explore.microrelate.type.DomainEdgeType;
import de.explore.microrelate.type.StandardEdgeType;
import de.explore.microrelate.type.StandardVertexType;

/**
 * Imports requirements into Relate and hangs them under the configuration of a
 * digital twin, the same way the Digital Thread Composer does:
 *
 * <pre>
 * DigitalTwin ─hasConfiguration→ Configuration ←belongsTo─ RequirementStructure ─hasChild→ Requirement
 * </pre>
 *
 * Twin and configuration are created in the Digital Twin Modeller: a twin and
 * a variant rule with the same name, which DSX exports to Relate. This service
 * only adds the requirements. Importing the same file again updates the
 * requirements instead of creating duplicates.
 */
@ApplicationScoped
public class RequirementImportService
{
	private static final Logger LOG = LoggerFactory.getLogger(RequirementImportService.class);

	/** Attribute that holds the requirement ID from the CSV file. */
	static final String ATTR_IDENTIFIER = "identifier";
	static final String ATTR_DESCRIPTION = "description";

	private final RelateTokenClient tokenClient;
	private final DigitalTwinRepository digitalTwinRepository;
	private final RequirementStructureRepository requirementStructureRepository;
	private final RequirementRepository requirementRepository;
	private final DomainEdgeRepository domainEdgeRepository;

	private final boolean offline;

	public RequirementImportService(RelateTokenClient tokenClient, DigitalTwinRepository digitalTwinRepository,
		RequirementStructureRepository requirementStructureRepository, RequirementRepository requirementRepository,
		DomainEdgeRepository domainEdgeRepository, ImporterConfig config)
	{
		this.offline = config.offline().enabled();
		this.tokenClient = tokenClient;
		this.digitalTwinRepository = digitalTwinRepository;
		this.requirementStructureRepository = requirementStructureRepository;
		this.requirementRepository = requirementRepository;
		this.domainEdgeRepository = domainEdgeRepository;
	}

	public RequirementImportResult importRequirements(String projectName, List<RequirementRow> rows)
	{
		if (offline)
		{
			// no explore instance: show what would go to Relate
			rows.forEach(row -> LOG.info("OFFLINE, not sent to Relate: requirement {} '{}' under twin {}", row.id(), row.title(), projectName));
			return new RequirementImportResult(projectName, 0, rows.size(), 0);
		}
		try
		{
			String token = tokenClient.getAuthorizationHeader();

			// 1. find the twin and its configuration, both exported by DSX
			Long twinId = findDigitalTwin(projectName, token);
			Long configurationId = findConfiguration(twinId, projectName, token);

			// 2. one requirement structure per configuration
			Long structureId = findOrCreateStructure(configurationId, projectName + " Requirements", token);

			// 3. create new requirements, update changed ones
			Map<String, Requirement> existing = loadRequirements(structureId, token);
			int created = 0;
			int updated = 0;
			for (RequirementRow row : rows)
			{
				Requirement requirement = toRequirement(row);
				Requirement known = existing.get(row.id());
				Long requirementId;
				if (known == null)
				{
					requirementId = requirementRepository.create(requirement, token).getId();
					created++;
				}
				else if (hasChanged(known, requirement))
				{
					// an update creates a new version of the vertex with a new id
					requirementId = requirementRepository.update(known.getId(), requirement, token).getId();
					updated++;
				}
				else
				{
					continue;
				}
				domainEdgeRepository.create(StandardEdgeType.HAS_CHILD, new DomainEdgeInput(structureId, requirementId), token);
			}

			LOG.info("Imported requirements into {}: {} created, {} updated, {} unchanged", projectName, created, updated, rows.size() - created - updated);
			return new RequirementImportResult(projectName, structureId, created, updated);
		}
		catch (ProcessingException | OidcClientException e)
		{
			LOG.error("Could not reach Relate", e);
			throw new WebApplicationException("Relate is not reachable: " + e.getMessage(), e, Status.BAD_GATEWAY);
		}
	}

	private Long findDigitalTwin(String name, String token)
	{
		// filter on the server: getAll() without a filter loads every twin of the
		// instance with all its edges
		GetQueryParameters byName = new GetQueryParameters();
		byName.name = Optional.of(name);
		return digitalTwinRepository.getAll(byName, token).stream()
			.filter(twin -> name.equals(twin.getName()))
			.map(DigitalTwin::getId)
			.findFirst()
			.orElseThrow(() -> new WebApplicationException("Digital twin '" + name + "' does not exist in Relate yet. "
				+ "Create it in the Digital Twin Modeller first, with a variant rule of the same name.", Status.CONFLICT));
	}

	private Long findConfiguration(Long twinId, String name, String token)
	{
		List<DomainVertexPojo> configurations = domainEdgeRepository
			.getDomainEdgesByDomainVertexId(twinId, List.<DomainEdgeType> of(StandardEdgeType.HAS_CONFIGURATION), token)
			.stream()
			.map(DomainEdgePojo::getTo)
			.filter(vertex -> vertex != null && StandardVertexType.CONFIGURATION == vertex.getEnumType())
			.toList();
		return configurations.stream()
			.filter(configuration -> name.equals(configuration.getName()))
			.map(DomainVertexPojo::getId)
			.findFirst()
			.orElseThrow(() -> new WebApplicationException("Digital twin '" + name + "' has no configuration named '" + name
				+ "', only " + configurations.stream().map(DomainVertexPojo::getName).toList(), Status.CONFLICT));
	}

	private Long findOrCreateStructure(Long configurationId, String name, String token)
	{
		// the structure points to the configuration: structure ─belongsTo→
		// configuration
		Long existing = domainEdgeRepository
			.getDomainEdgesByDomainVertexId(configurationId, List.<DomainEdgeType> of(StandardEdgeType.BELONGS_TO), token)
			.stream()
			.map(DomainEdgePojo::getFrom)
			.filter(vertex -> vertex != null && StandardVertexType.REQUIREMENT_STRUCTURE == vertex.getEnumType())
			.map(DomainVertexPojo::getId)
			.findFirst()
			.orElse(null);
		if (existing != null)
		{
			return existing;
		}

		RequirementStructure structure = new RequirementStructure();
		structure.setName(name);
		Long structureId = requirementStructureRepository.create(structure, token).getId();
		domainEdgeRepository.create(StandardEdgeType.BELONGS_TO, new DomainEdgeInput(structureId, configurationId), token);
		LOG.info("Created requirement structure {} under configuration {}", structureId, configurationId);
		return structureId;
	}

	private Map<String, Requirement> loadRequirements(Long structureId, String token)
	{
		List<Long> childIds = domainEdgeRepository
			.getDomainEdgesByDomainVertexId(structureId, List.<DomainEdgeType> of(StandardEdgeType.HAS_CHILD), token)
			.stream()
			.filter(edge -> edge.getFrom() != null && structureId.equals(edge.getFrom().getId()))
			.map(edge -> edge.getTo().getId())
			.toList();
		Map<String, Requirement> byIdentifier = new HashMap<>();
		if (!childIds.isEmpty())
		{
			requirementRepository.getByIds(childIds, token)
				.forEach(requirement -> byIdentifier.put(requirement.getAttributes().get(ATTR_IDENTIFIER), requirement));
		}
		return byIdentifier;
	}

	static Requirement toRequirement(RequirementRow row)
	{
		Requirement requirement = new Requirement();
		requirement.setName(row.title());
		Map<String, String> attributes = new HashMap<>();
		attributes.put(ATTR_IDENTIFIER, row.id());
		attributes.put(ATTR_DESCRIPTION, row.description());
		requirement.setAttributes(attributes);
		return requirement;
	}

	private static boolean hasChanged(Requirement known, Requirement requirement)
	{
		return !Objects.equals(known.getName(), requirement.getName())
			|| !Objects.equals(known.getAttributes().get(ATTR_DESCRIPTION), requirement.getAttributes().get(ATTR_DESCRIPTION));
	}
}
