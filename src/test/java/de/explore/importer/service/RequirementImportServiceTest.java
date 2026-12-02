package de.explore.importer.service;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import org.junit.jupiter.api.Test;

import de.explore.importer.model.RequirementRow;
import de.explore.microrelate.pojo.Requirement;

class RequirementImportServiceTest
{
	@Test
	void shouldMapRowToRequirement()
	{
		// given
		RequirementRow row = new RequirementRow("REQ-002", "Bremsweg", "Stillstand innerhalb von 1000 m");

		// when
		Requirement requirement = RequirementImportService.toRequirement(row);

		// then
		assertThat(requirement.getName(), is("Bremsweg"));
		assertThat(requirement.getAttributes().get(RequirementImportService.ATTR_IDENTIFIER), is("REQ-002"));
		assertThat(requirement.getAttributes().get(RequirementImportService.ATTR_DESCRIPTION), is("Stillstand innerhalb von 1000 m"));
	}
}
