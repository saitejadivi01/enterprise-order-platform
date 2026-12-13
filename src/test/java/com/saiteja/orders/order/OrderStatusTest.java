package com.saiteja.orders.order;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OrderStatusTest {
    @Test void reservationCanBeConfirmedOrCancelled() {
        assertTrue(OrderStatus.RESERVED.canTransitionTo(OrderStatus.CONFIRMED));
        assertTrue(OrderStatus.RESERVED.canTransitionTo(OrderStatus.CANCELLED));
        assertFalse(OrderStatus.RESERVED.canTransitionTo(OrderStatus.RESERVED));
    }
    @Test void terminalStatesCannotTransition() {
        for (OrderStatus target : OrderStatus.values()) {
            assertFalse(OrderStatus.CONFIRMED.canTransitionTo(target));
            assertFalse(OrderStatus.CANCELLED.canTransitionTo(target));
        }
    }
}
