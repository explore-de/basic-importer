package de.explore.importer.config;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

/**
 * All settings of the importer. Each value can be overridden by an environment
 * variable, e.g. {@code de.explore.dsx.topic} by {@code DE_EXPLORE_DSX_TOPIC}.
 */
@ConfigMapping(prefix = "de.explore")
public interface ImporterConfig
{
	Dsx dsx();

	FileService fileservice();

	Kafka kafka();

	Avro avro();

	Offline offline();

	/**
	 * Working without an explore instance: uploads go to a local directory,
	 * the Kafka message and the Relate calls are only logged. On in dev mode.
	 */
	interface Offline
	{
		@WithDefault("false")
		boolean enabled();

		/** Where the files that would have been uploaded are written. */
		@WithDefault("target/explore-offline")
		String directory();
	}

	interface Dsx
	{
		/** Kafka topic DSX reads thread imports from. */
		String topic();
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
	}

	interface Avro
	{
		/** URL of the Apicurio schema registry. */
		String url();

		/** Bucket the zipped tree is stored in until DSX picks it up. */
		String bucket();
	}
}
