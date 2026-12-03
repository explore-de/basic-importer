package de.explore.importer.dto;

/**
 * What a requirements import did: the structure the requirements hang under and
 * how many were created or updated.
 */
public record RequirementImportResult(String projectName, long requirementStructureId, int created, int updated)
{
}
