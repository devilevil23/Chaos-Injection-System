package com.chaos.events;

public final class Topics {
    private Topics() {}

    public static final String ORDERS_EVENTS = "orders.events";
    public static final String CHAOS_EVENTS = "chaos.events";
    public static final String SYSTEM_METRICS = "system.metrics";

    public static final String CDC_USERS = "cdc.public.users";
    public static final String CDC_ORDERS = "cdc.public.orders";

    public static final String ORDERS_EVENTS_DLT = "orders.events.DLT";
    public static final String CHAOS_EVENTS_DLT = "chaos.events.DLT";
}
