package com.commercecore.diaz.catalog.attribute;

import com.commercecore.diaz.platform.http.error.ProblemExceptionMapper;
import io.quarkus.arc.properties.IfBuildProperty;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

@Provider
@IfBuildProperty(name = "commercecore.hu010.candidate", stringValue = "true")
public class AttributeProblemMapper implements ExceptionMapper<AttributeFailure> {
    private final ProblemExceptionMapper problems;

    public AttributeProblemMapper(ProblemExceptionMapper problems) {
        this.problems = problems;
    }

    @Override public Response toResponse(AttributeFailure failure) {
        int status = switch (failure.kind()) {
            case INVALID -> 400;
            case MISSING -> 404;
            case CONFLICT -> 409;
            case TECHNICAL -> 500;
        };
        return problems.toResponse(new WebApplicationException(status));
    }
}
