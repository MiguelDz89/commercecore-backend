package com.commercecore.diaz.platform.http.error;

import com.commercecore.diaz.tenant.application.DuplicateTenantSlugException;
import com.commercecore.diaz.identity.application.MembershipConflictException;
import com.commercecore.diaz.catalog.application.CategoryConflictException;
import com.commercecore.diaz.catalog.application.CatalogSettingsConflictException;
import com.commercecore.diaz.catalog.application.ProductBatchLimitExceededException;
import com.commercecore.diaz.catalog.application.ProductConflictException;
import com.commercecore.diaz.catalog.application.ProductStatusConflictException;
import com.commercecore.diaz.catalog.application.ProductPublicationConflictException;
import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.sql.SQLTransientConnectionException;
import java.sql.SQLRecoverableException;
import java.sql.SQLException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.UUID;

@Provider
public class ProblemExceptionMapper implements ExceptionMapper<Exception> {
    @Context UriInfo uri;
    @Override public Response toResponse(Exception exception) {
        Response original = exception instanceof WebApplicationException web ? web.getResponse() : null;
        if (original != null && original.getStatus() < 400) return original;
        int status=classify(exception);
        var response = original == null ? Response.status(status) : Response.fromResponse(original).status(status);
        response.header(HttpHeaders.CONTENT_LENGTH, null).type("application/problem+json");
        String instance = uri==null ? null : (uri.getPath().startsWith("/") ? uri.getPath() : "/"+uri.getPath());
        if (status == 401) {
            if (original == null || original.getHeaderString(HttpHeaders.WWW_AUTHENTICATE) == null) {
                response.header(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            }
            return response.entity(ProblemDetails.authenticationRequired(instance)).build();
        }
        String title=switch(status) { case 400 -> "Solicitud inválida"; case 403 -> "Operación denegada";
            case 404 -> "Recurso no encontrado"; case 409 -> "Conflicto"; case 422 -> "Solicitud no procesable";
            case 503 -> "Servicio no disponible"; default -> status < 500 ? "Solicitud rechazada" : "Error interno"; };
        String detail=switch(status) { case 400 -> "Compruebe los datos enviados.";
            case 403 -> "No se puede realizar esta operación."; case 404 -> "El recurso no está disponible."; case 409 -> "La operación entra en conflicto con el estado actual.";
            case 422 -> "El lote supera el límite permitido para la operación.";
            case 503 -> "Una dependencia no está disponible temporalmente."; default -> "No se pudo completar la operación."; };
        var problem=new ProblemDetails("about:blank",title,status,detail,instance,UUID.randomUUID().toString());
        if (status == 409) {
            var publication = findCause(exception, ProductPublicationConflictException.class);
            if (publication != null) {
                var conflicts = publication.conflicts().stream()
                        .map(item -> new ProductPublicationConflictProblem.Conflict(item.productId(), item.code())).toList();
                return response.entity(new ProductPublicationConflictProblem(problem, conflicts)).build();
            }
            var conflict = findCause(exception, ProductStatusConflictException.class);
            if (conflict != null) {
                var conflicts = conflict.conflicts().stream()
                        .map(item -> new ProductStatusConflictProblem.Conflict(item.productId(), item.code(), item.variantId()))
                        .toList();
                return response.entity(new ProductStatusConflictProblem(problem, conflicts)).build();
            }
        }
        if (status == 422) {
            var limit = findCause(exception, ProductBatchLimitExceededException.class);
            if (limit != null) {
                return response.entity(new ProductBatchLimitProblem(problem, ProductBatchLimitProblem.Code.BATCH_LIMIT_EXCEEDED,
                        limit.maxAllowed(), limit.requestedCount())).build();
            }
        }
        return response.entity(problem).build();
    }

    private static <T extends Throwable> T findCause(Throwable error, Class<T> type) {
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable cause = error; cause != null && seen.add(cause); cause = cause.getCause()) {
            if (type.isInstance(cause)) return type.cast(cause);
        }
        return null;
    }
    private boolean isMembershipRequest() {
        return uri!=null && uri.getPath().matches("/?api/v1/tenants/[^/]+/(?:memberships|roles|categories|products|exchange-rates|catalog-settings)(?:/.*)?");
    }
    private int classify(Throwable error) {
        Set<Throwable> seen=Collections.newSetFromMap(new IdentityHashMap<>());
        for(Throwable e=error; e!=null && seen.add(e); e=e.getCause()) {
            if(e instanceof ProductBatchLimitExceededException) return 422;
            if(e instanceof DuplicateTenantSlugException || e instanceof MembershipConflictException || e instanceof CategoryConflictException || e instanceof ProductConflictException || e instanceof CatalogSettingsConflictException) return 409;
            if(e instanceof SecurityException) return isMembershipRequest() ? 404 : 403;
            if(e instanceof ConstraintViolationException || e instanceof IllegalArgumentException) return 400;
            if(e instanceof SQLTransientConnectionException || e instanceof SQLRecoverableException) return 503;
            if(e instanceof SQLException sql && ("08006".equals(sql.getSQLState()) || "08001".equals(sql.getSQLState()))) return 503;
            if(e instanceof WebApplicationException web && web.getResponse().getStatus()>=400)
                return web.getResponse().getStatus();
        }
        return 500;
    }
}
