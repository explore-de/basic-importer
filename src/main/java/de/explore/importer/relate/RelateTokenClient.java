package de.explore.importer.relate;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import io.quarkus.oidc.client.NamedOidcClient;
import io.quarkus.oidc.client.OidcClient;

/**
 * Gets the token for calling Relate with the importer's own client credentials
 * ({@code quarkus.oidc-client.relate.*}). The OIDC client caches and refreshes
 * the token.
 */
@ApplicationScoped
public class RelateTokenClient
{
	@Inject
	@NamedOidcClient("relate")
	OidcClient oidcClient;

	public String getAuthorizationHeader()
	{
		return "Bearer " + oidcClient.getTokens().await().indefinitely().getAccessToken();
	}
}
