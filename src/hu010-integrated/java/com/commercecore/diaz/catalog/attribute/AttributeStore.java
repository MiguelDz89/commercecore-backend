package com.commercecore.diaz.catalog.attribute;

import static com.commercecore.diaz.catalog.attribute.Attributes.*;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface AttributeStore {
    Optional<Definition> definition(UUID tenant, UUID attribute);
    List<Definition> definitions(UUID tenant, int offset, int limit);
    Optional<Option> option(UUID tenant, UUID attribute, UUID option);
    List<Option> options(UUID tenant, UUID attribute, int offset, int limit);
    Optional<Association> association(UUID tenant, UUID attribute, UUID category);
    List<Association> associations(UUID tenant, UUID attribute, int offset, int limit);
    Optional<ProductScope> product(UUID tenant, UUID product);
    List<Characteristic> characteristics(UUID tenant, UUID product);
    Optional<CurrentValue> current(UUID tenant, UUID product, UUID attribute);
    boolean hasIncompleteActiveRequirement(UUID tenant, UUID attribute);
    boolean hasOrphanedLiveValue(UUID tenant, UUID attribute);

    void createDefinition(UUID tenant, Definition definition);
    long editDefinition(UUID tenant, Definition definition);
    long writeOption(UUID tenant, UUID attribute, long version, Option option, boolean create);
    long writeAssociation(UUID tenant, UUID attribute, long version, UUID category, Boolean required);
    ValueResult writeValues(UUID tenant, UUID product, long version, List<Change> changes);
}
