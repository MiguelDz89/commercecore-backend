package com.commercecore.diaz.platform.http.error;

import io.quarkus.security.AuthenticationFailedException;
import io.vertx.core.json.Json;
import io.vertx.ext.web.Router;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

/** Preserve the challenge set by Quarkus when authentication fails before JAX-RS. */
@ApplicationScoped
public class AuthenticationProblemHandler {
    void install(@Observes Router router) {
        router.route().failureHandler(ctx -> {
            String path=ctx.request().path();
            boolean api=path.startsWith("/api/v1/");
            if (api && !ctx.response().ended() && (ctx.statusCode()==401 || ctx.failure() instanceof AuthenticationFailedException)) {
                ctx.response().setStatusCode(401).putHeader("Content-Type","application/problem+json");
                if (!ctx.response().headers().contains("WWW-Authenticate")) ctx.response().putHeader("WWW-Authenticate","Bearer");
                ctx.response().end(Json.encode(ProblemDetails.authenticationRequired(path)));
            } else ctx.next();
        });
    }
}
