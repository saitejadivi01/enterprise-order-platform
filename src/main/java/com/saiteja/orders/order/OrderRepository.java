package com.saiteja.orders.order;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class OrderRepository {
    private final JdbcClient jdbc;
    private static final RowMapper<Order> ORDER = (rs, n) -> new Order(
        rs.getObject("id", UUID.class), rs.getString("sku"), rs.getInt("quantity"),
        OrderStatus.valueOf(rs.getString("status")), rs.getLong("version"),
        rs.getObject("created_at", OffsetDateTime.class).toInstant(),
        rs.getObject("updated_at", OffsetDateTime.class).toInstant());
    record RequestKey(String sku, int quantity, UUID orderId) { }
    public OrderRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    boolean claim(String owner, String key, String sku, int quantity, UUID id) {
        return jdbc.sql("""
            INSERT INTO idempotency_keys(owner, request_key, sku, quantity, order_id)
            VALUES (:owner,:key,:sku,:quantity,:id) ON CONFLICT (owner,request_key) DO NOTHING
            """).param("owner", owner).param("key", key).param("sku", sku)
            .param("quantity", quantity).param("id", id).update() == 1;
    }
    RequestKey existingKey(String owner, String key) {
        return jdbc.sql("SELECT sku, quantity, order_id FROM idempotency_keys WHERE owner=:owner AND request_key=:key")
            .param("owner", owner).param("key", key)
            .query((rs,n) -> new RequestKey(rs.getString(1),rs.getInt(2),rs.getObject(3, UUID.class))).single();
    }
    boolean reserve(String sku, int quantity) {
        return jdbc.sql("UPDATE inventory SET available=available-:quantity WHERE sku=:sku AND available>=:quantity")
            .param("sku", sku).param("quantity", quantity).update() == 1;
    }
    void release(String sku, int quantity) {
        jdbc.sql("UPDATE inventory SET available=available+:quantity WHERE sku=:sku")
            .param("sku",sku).param("quantity",quantity).update();
    }
    Order insert(UUID id, String owner, String sku, int quantity) {
        return jdbc.sql("""
            INSERT INTO orders(id,owner,sku,quantity,status) VALUES (:id,:owner,:sku,:quantity,'RESERVED') RETURNING *
            """).param("id",id).param("owner",owner).param("sku",sku).param("quantity",quantity).query(ORDER).single();
    }
    Optional<Order> find(String owner, UUID id, boolean lock) {
        return jdbc.sql("SELECT * FROM orders WHERE owner=:owner AND id=:id" + (lock ? " FOR UPDATE" : ""))
            .param("owner",owner).param("id",id).query(ORDER).optional();
    }
    List<Order> list(String owner, int limit, long offset) {
        return jdbc.sql("SELECT * FROM orders WHERE owner=:owner ORDER BY created_at DESC,id DESC LIMIT :limit OFFSET :offset")
            .param("owner",owner).param("limit",limit).param("offset",offset).query(ORDER).list();
    }
    Order transition(Order order, OrderStatus status) {
        return jdbc.sql("""
            UPDATE orders SET status=:status,version=version+1,updated_at=now() WHERE id=:id RETURNING *
            """).param("status",status.name()).param("id",order.id()).query(ORDER).single();
    }
    void appendEvent(Order order) {
        jdbc.sql("""
            INSERT INTO order_events(event_id,order_id,order_version,event_type,payload)
            VALUES (:event,:id,:version,:type,jsonb_build_object('orderId',CAST(:id AS text),'sku',CAST(:sku AS text),
              'quantity',CAST(:quantity AS integer),'status',CAST(:status AS text),'version',CAST(:version AS bigint)))
            """).param("event",UUID.randomUUID()).param("id",order.id()).param("version",order.version())
            .param("type","ORDER_"+order.status().name()).param("sku",order.sku()).param("quantity",order.quantity())
            .param("status",order.status().name()).update();
    }
}
