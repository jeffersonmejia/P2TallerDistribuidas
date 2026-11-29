package edu.restaurant.features.orders.application;

public interface OrderCompletionSyncPort {
    void sync(OrderCompletedEvent event);
}
