package de.explore.importer.dto;

import java.util.List;

/**
 * What an import did: the DSX thread it went into, how many BOM rows were sent
 * and which CAD files were uploaded. DSX imports asynchronously, so the thread
 * appears shortly after this answer.
 */
public record ImportResult(String projectName, String threadKey, int bomItemCount, List<String> uploadedFiles)
{
}
