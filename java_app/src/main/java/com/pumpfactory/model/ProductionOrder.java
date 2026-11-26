package com.pumpfactory.model;

import java.time.LocalDate;

public class ProductionOrder implements Comparable<ProductionOrder> {
    private final int orderId;
    private final String companyName;
    private final int modelId;
    private final String modelName;
    private final int quantity;
    private final int priority;
    private final LocalDate orderDate;
    private final LocalDate deadlineDate;
    private final String status;
    private final double totalCost;
    private final String assemblerName;

    public ProductionOrder(int orderId, String companyName, int modelId, String modelName,
                           int quantity, int priority, LocalDate orderDate, LocalDate deadlineDate,
                           String status, double totalCost, String assemblerName) {
        this.orderId = orderId;
        this.companyName = companyName;
        this.modelId = modelId;
        this.modelName = modelName;
        this.quantity = quantity;
        this.priority = priority;
        this.orderDate = orderDate;
        this.deadlineDate = deadlineDate;
        this.status = status;
        this.totalCost = totalCost;
        this.assemblerName = assemblerName;
    }

    @Override
    public int compareTo(ProductionOrder other) {
        int cmp = Integer.compare(this.priority, other.priority);
        if (cmp != 0) return cmp;
        cmp = this.deadlineDate.compareTo(other.deadlineDate);
        if (cmp != 0) return cmp;
        return Integer.compare(this.orderId, other.orderId);
    }

    public int getOrderId() { return orderId; }
    public String getCompanyName() { return companyName; }
    public int getModelId() { return modelId; }
    public String getModelName() { return modelName; }
    public int getQuantity() { return quantity; }
    public int getPriority() { return priority; }
    public LocalDate getOrderDate() { return orderDate; }
    public LocalDate getDeadlineDate() { return deadlineDate; }
    public String getStatus() { return status; }
    public double getTotalCost() { return totalCost; }
    public String getAssemblerName() { return assemblerName; }
}