package de.explore.importer.rest;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

/**
 * Runs the importer as in dev mode: no file service, Kafka or Relate.
 */
public class OfflineProfile implements QuarkusTestProfile
{
	static final String DIRECTORY = "target/explore-offline-test";

	@Override
	public Map<String, String> getConfigOverrides()
	{
		return Map.of("de.explore.offline.enabled", "true", "de.explore.offline.directory", DIRECTORY);
	}
}
