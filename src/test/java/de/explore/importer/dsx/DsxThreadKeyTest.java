package de.explore.importer.dsx;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class DsxThreadKeyTest
{
	@Test
	void shouldDeriveKeyFromProjectName()
	{
		// given
		String projectName = "  Zug Übersicht 2030 / Linie_3 ";

		// when
		String key = DsxThreadKey.of(projectName);

		// then
		assertThat(key, is("zug-ubersicht-2030-linie_3"));
	}

	@Test
	void shouldRejectNameWithoutLetterOrDigit()
	{
		// given
		String projectName = "???";

		// when
		IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> DsxThreadKey.of(projectName));

		// then
		assertThat(e.getMessage(), containsString("contains no letter or digit"));
	}
}
