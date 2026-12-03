package de.explore.importer.rest;

import jakarta.ws.rs.WebApplicationException;

import org.jboss.resteasy.reactive.RestResponse;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

import de.explore.importer.dto.ErrorBody;

/**
 * Returns the message of every {@link WebApplicationException} as JSON, so the
 * caller sees why an import failed instead of an empty response.
 */
public class ErrorMapper
{
	@ServerExceptionMapper
	public RestResponse<ErrorBody> map(WebApplicationException e)
	{
		int status = e.getResponse().getStatus();
		return RestResponse.ResponseBuilder.<ErrorBody> create(status)
			.entity(new ErrorBody(status, e.getMessage()))
			.build();
	}
}
