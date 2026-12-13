package com.saiteja.orders.order;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.UUID;
import static com.saiteja.orders.order.OrderException.Kind.*;

@Service
public class OrderService {
    private final OrderRepository repository;
    public OrderService(OrderRepository repository) { this.repository = repository; }
    public record Creation(Order order, boolean replay) { }

    @Transactional(timeout=10)
    public Creation create(String owner, String key, String sku, int quantity) {
        UUID id = UUID.randomUUID();
        if (!repository.claim(owner,key,sku,quantity,id)) {
            var existing = repository.existingKey(owner,key);
            if (!existing.sku().equals(sku) || existing.quantity() != quantity)
                throw new OrderException(CONFLICT,"Idempotency key was already used for a different request");
            return new Creation(get(owner,existing.orderId()),true);
        }
        if (!repository.reserve(sku,quantity))
            throw new OrderException(CONFLICT,"Inventory unavailable for requested SKU and quantity");
        Order order = repository.insert(id,owner,sku,quantity);
        repository.appendEvent(order);
        return new Creation(order,false);
    }
    @Transactional(readOnly=true)
    public Order get(String owner, UUID id) {
        return repository.find(owner,id,false).orElseThrow(() -> new OrderException(NOT_FOUND,"Order not found"));
    }
    @Transactional(readOnly=true)
    public List<Order> list(String owner, int page, int size) {
        return repository.list(owner,size,(long)page*size);
    }
    @Transactional(timeout=10)
    public Order transition(String owner, UUID id, OrderStatus target) {
        Order order = repository.find(owner,id,true).orElseThrow(() -> new OrderException(NOT_FOUND,"Order not found"));
        if (order.status() == target) return order;
        if (!order.status().canTransitionTo(target))
            throw new OrderException(CONFLICT,"Cannot transition from "+order.status()+" to "+target);
        if (target == OrderStatus.CANCELLED) repository.release(order.sku(),order.quantity());
        Order changed = repository.transition(order,target);
        repository.appendEvent(changed);
        return changed;
    }
}
