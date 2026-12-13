package com.saiteja.orders.order;

public final class OrderException extends RuntimeException {
    public enum Kind { NOT_FOUND, CONFLICT, BAD_REQUEST }
    private final Kind kind;
    public OrderException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }
    public Kind kind() { return kind; }
}
