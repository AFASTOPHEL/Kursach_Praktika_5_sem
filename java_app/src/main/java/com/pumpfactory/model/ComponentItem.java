package com.pumpfactory.model;

public class ComponentItem {
    private final int componentId;
    private final String sku;
    private final String componentName;
    private final String category;
    private final int stockQty;
    private final int minStockQty;
    private final double unitPrice;
    private final int qtyRequired;

    public ComponentItem(int componentId, String sku, String componentName, String category,
                         int stockQty, int minStockQty, double unitPrice, int qtyRequired) {
        this.componentId = componentId;
        this.sku = sku;
        this.componentName = componentName;
        this.category = category;
        this.stockQty = stockQty;
        this.minStockQty = minStockQty;
        this.unitPrice = unitPrice;
        this.qtyRequired = qtyRequired;
    }

    public boolean isLowStock() {
        return stockQty <= minStockQty;
    }

    public int getComponentId() { return componentId; }
    public String getSku() { return sku; }
    public String getComponentName() { return componentName; }
    public String getCategory() { return category; }
    public int getStockQty() { return stockQty; }
    public int getMinStockQty() { return minStockQty; }
    public double getUnitPrice() { return unitPrice; }
    public int getQtyRequired() { return qtyRequired; }
}