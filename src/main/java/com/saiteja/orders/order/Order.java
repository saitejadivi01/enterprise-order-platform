package com.saiteja.orders.order;

import java.time.Instant;
import java.util.UUID;

public record Order(UUID id, String sku, int quantity, OrderStatus status,
                    long version, Instant createdAt, Instant updatedAt) { }
