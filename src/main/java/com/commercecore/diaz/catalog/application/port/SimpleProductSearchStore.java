package com.commercecore.diaz.catalog.application.port;

import com.commercecore.diaz.catalog.application.SimpleProductSearchPage.Item;
import com.commercecore.diaz.catalog.application.SimpleProductSearchQuery;
import java.util.List;
import java.util.UUID;

public interface SimpleProductSearchStore {
    List<Item> findPage(UUID tenantId, SimpleProductSearchQuery query);
}
