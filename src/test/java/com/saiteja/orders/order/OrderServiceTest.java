package com.saiteja.orders.order;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class OrderServiceTest {
    private final OrderRepository repository = mock(OrderRepository.class);
    private final OrderService service = new OrderService(repository);
    private final UUID id = UUID.randomUUID();
    private final Order reserved = new Order(id,"SKU",2,OrderStatus.RESERVED,0,Instant.EPOCH,Instant.EPOCH);

    @Test void duplicateRequestDoesNotReserveAgain() {
        when(repository.existingKey("alice","key")).thenReturn(new OrderRepository.RequestKey("SKU",2,id));
        when(repository.find("alice",id,false)).thenReturn(Optional.of(reserved));
        assertTrue(service.create("alice","key","SKU",2).replay());
        verify(repository,never()).reserve(anyString(),anyInt());
    }
    @Test void reusedKeyWithDifferentPayloadConflicts() {
        when(repository.existingKey("alice","key")).thenReturn(new OrderRepository.RequestKey("SKU",2,id));
        assertEquals(OrderException.Kind.CONFLICT,assertThrows(OrderException.class,
            () -> service.create("alice","key","SKU",3)).kind());
    }
    @Test void insufficientStockDoesNotInsertOrder() {
        when(repository.claim(eq("alice"),eq("key"),eq("SKU"),eq(2),any(UUID.class))).thenReturn(true);
        assertThrows(OrderException.class,() -> service.create("alice","key","SKU",2));
        verify(repository,never()).insert(any(),anyString(),anyString(),anyInt());
    }
    @Test void cancellationRestoresStockOnlyOnce() {
        Order cancelled = new Order(id,"SKU",2,OrderStatus.CANCELLED,1,Instant.EPOCH,Instant.EPOCH);
        when(repository.find("alice",id,true)).thenReturn(Optional.of(reserved),Optional.of(cancelled));
        when(repository.transition(reserved,OrderStatus.CANCELLED)).thenReturn(cancelled);
        assertEquals(cancelled,service.transition("alice",id,OrderStatus.CANCELLED));
        assertEquals(cancelled,service.transition("alice",id,OrderStatus.CANCELLED));
        verify(repository,times(1)).release("SKU",2);
        verify(repository,times(1)).appendEvent(cancelled);
    }
}
