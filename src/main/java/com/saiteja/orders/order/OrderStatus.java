package com.saiteja.orders.order;

public enum OrderStatus {
    RESERVED, CONFIRMED, CANCELLED;

    public boolean canTransitionTo(OrderStatus target) {
        return this == RESERVED && (target == CONFIRMED || target == CANCELLED);
    }
}
