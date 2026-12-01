package com.mercatus.gateway.support;

import org.springframework.test.context.DynamicPropertyRegistry;

public final class Downstreams {

    public static final DownstreamStub CATALOG = DownstreamStub.start();
    public static final DownstreamStub CUSTOMER = DownstreamStub.start();
    public static final DownstreamStub INVENTORY = DownstreamStub.start();
    public static final DownstreamStub ORDER = DownstreamStub.start();

    private Downstreams() {
    }

    public static void register(DynamicPropertyRegistry registry) {
        registry.add("CATALOG_URL", CATALOG::url);
        registry.add("CUSTOMER_URL", CUSTOMER::url);
        registry.add("INVENTORY_URL", INVENTORY::url);
        registry.add("ORDER_URL", ORDER::url);
    }

    public static void reset() {
        CATALOG.reset();
        CUSTOMER.reset();
        INVENTORY.reset();
        ORDER.reset();
    }
}
