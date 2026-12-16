package de.explore.importer.dsx;

import java.text.Normalizer;
import java.util.Locale;

/**
 * DSX addresses a digital thread by a key of letters, digits, '.', '_' and
 * '-'. The importer derives it from the project name, like the Digital Thread
 * Composer does: "Zug 2030" becomes {@code zug-2030}.
 */
public final class DsxThreadKey
{
	private static final int MAX_LENGTH = 128;

	private DsxThreadKey()
	{
	}

	/**
	 * @throws IllegalArgumentException
	 *             if the name contains no letter or digit to build a key from
	 */
	public static String of(String projectName)
	{
		String key = Normalizer.normalize(projectName, Normalizer.Form.NFKD)
			.replaceAll("\\p{M}", "")
			.toLowerCase(Locale.ROOT)
			.replaceAll("[^a-z0-9._-]+", "-")
			.replaceAll("^-+|-+$", "");
		key = key.length() > MAX_LENGTH ? key.substring(0, MAX_LENGTH) : key;
		if (key.isEmpty())
		{
			throw new IllegalArgumentException("\"" + projectName + "\" contains no letter or digit to name a DSX thread");
		}
		return key;
	}
}
