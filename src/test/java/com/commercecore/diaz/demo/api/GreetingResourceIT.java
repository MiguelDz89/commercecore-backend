package com.commercecore.diaz.demo.api;

import com.commercecore.diaz.identity.SprintOneIntegrationResource;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusIntegrationTest;

@QuarkusIntegrationTest
@QuarkusTestResource(value = SprintOneIntegrationResource.class, restrictToAnnotatedClass = true)
class GreetingResourceIT extends GreetingResourceTest {
    // Execute the same tests but in packaged mode.
}
