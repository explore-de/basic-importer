package de.explore.importer.dto;

import java.util.List;

/**
 * What an import did: the twin it went into, how many BOM rows were sent to PLM
 * and which CAD files were uploaded.
 */
public record ImportResult(String projectName, long projectId, int bomItemCount, List<String> uploadedFiles)
{
}
