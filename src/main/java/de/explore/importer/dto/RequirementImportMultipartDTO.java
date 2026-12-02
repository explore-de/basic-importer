package de.explore.importer.dto;

import java.io.InputStream;

import jakarta.ws.rs.core.MediaType;

import org.jboss.resteasy.reactive.PartType;
import org.jboss.resteasy.reactive.RestForm;

public class RequirementImportMultipartDTO
{
	@RestForm("projectName")
	@PartType(MediaType.TEXT_PLAIN)
	String projectName;

	@RestForm("csv")
	@PartType(MediaType.APPLICATION_OCTET_STREAM)
	InputStream csvFile;

	public String getProjectName()
	{
		return projectName;
	}

	public InputStream getCsvFile()
	{
		return csvFile;
	}
}
