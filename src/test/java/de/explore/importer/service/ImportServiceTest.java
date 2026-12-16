package de.explore.importer.service;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;

import org.junit.jupiter.api.Test;

import de.explore.ads.avro.generated.ZipImport;

class ImportServiceTest
{
	@Test
	void shouldAddressTheThreadAndTheZip()
	{
		// given
		String threadKey = "train";
		String file = "avro-bucket/train-1734350000000.zip";

		// when
		ZipImport message = ImportService.zipImport(threadKey, file, "user-sub");

		// then
		assertThat(message.getProjectUid(), is("train"));
		assertThat(message.getFilename(), is("avro-bucket/train-1734350000000.zip"));
		assertThat(message.getLrtId(), is(""));
		assertThat(message.getUserIdentifiers(), contains("user-sub"));
	}

	@Test
	void shouldSendNoUserWithoutLogin()
	{
		// given
		String user = null;

		// when
		ZipImport message = ImportService.zipImport("train", "avro-bucket/train.zip", user);

		// then
		assertThat(message.getUserIdentifiers(), is(empty()));
	}
}
