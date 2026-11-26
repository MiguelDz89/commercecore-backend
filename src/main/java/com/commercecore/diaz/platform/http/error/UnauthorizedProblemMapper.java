package com.commercecore.diaz.platform.http.error;

import io.quarkus.security.UnauthorizedException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

@Provider
public class UnauthorizedProblemMapper implements ExceptionMapper<UnauthorizedException> {
    @Context UriInfo uri;
    @Override public Response toResponse(UnauthorizedException error) {
        var problem=ProblemDetails.authenticationRequired(
                uri==null ? null : (uri.getPath().startsWith("/") ? uri.getPath() : "/"+uri.getPath()));
        return Response.status(401).header("WWW-Authenticate","Bearer").type("application/problem+json").entity(problem).build();
    }
}
