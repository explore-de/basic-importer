package de.explore.importer.config;

import io.smallrye.config.ConfigMapping;

import de.exentra.explore.plm.avro.OemType;

/**
 * All settings of the importer. Each value can be overridden by an environment
 * variable, e.g. {@code de.explore.plm.url} by {@code DE_EXPLORE_PLM_URL}.
 */
@ConfigMapping(prefix = "de.explore")
public interface ImporterConfig
{
	Project project();

	Plm plm();

	FileService fileservice();

	Kafka kafka();

	Avro avro();

	/** Metadata of the PLM project (the digital twin) an import creates. */
	interface Project
	{
		String description();

		String category();

		OemType oem();
	}

	interface Plm
	{
		String url();

		String token();
	}

	interface FileService
	{
		String url();

		String token();

		/** Bucket the CAD files are uploaded to. */
		String bucket();
	}

	interface Kafka
	{
		String broker();

		String topic();
	}

	interface Avro
	{
		/** URL of the Apicurio schema registry. */
		String url();

		/** Bucket the Avro tree is stored in before PLM picks it up. */
		String bucket();
	}
}
