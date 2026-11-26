package com.pumpfactory.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import com.pumpfactory.model.ComponentItem;
import com.pumpfactory.model.ProductionOrder;
import com.pumpfactory.model.Pump;
import com.pumpfactory.model.QualityTestResult;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

public class ProductionService {

    public static final Set<String> ACTIVE_STATUSES = Collections.unmodifiableSet(
            new HashSet<String>(Arrays.asList("NEW", "RESERVED", "IN_PRODUCTION", "REWORK"))
    );

    public static class BomReport {
        private final Map<String, Integer> requiredBySku;
        private final List<String> deficitDescriptions;
        private final Set<String> deficitSkus;
        private final double materialsCostPerUnit;

        public BomReport(Map<String, Integer> requiredBySku, List<String> deficitDescriptions,
                         Set<String> deficitSkus, double materialsCostPerUnit) {
            this.requiredBySku = requiredBySku;
            this.deficitDescriptions = deficitDescriptions;
            this.deficitSkus = deficitSkus;
            this.materialsCostPerUnit = materialsCostPerUnit;
        }

        public boolean canProduce() { return deficitSkus.isEmpty(); }
        public Map<String, Integer> getRequiredBySku() { return requiredBySku; }
        public List<String> getDeficitDescriptions() { return deficitDescriptions; }
        public Set<String> getDeficitSkus() { return deficitSkus; }
        public double getMaterialsCostPerUnit() { return materialsCostPerUnit; }
    }

    public static class AnalyticsReport {
        private final int totalOrders;
        private final Map<String, Integer> statusCounts;
        private final double completedRevenue;
        private final double activePipelineValue;
        private final int totalTests;
        private final int failedTests;
        private final double defectRatePct;
        private final List<ComponentItem> lowStockComponents;

        public AnalyticsReport(int totalOrders, Map<String, Integer> statusCounts,
                               double completedRevenue, double activePipelineValue,
                               int totalTests, int failedTests, double defectRatePct,
                               List<ComponentItem> lowStockComponents) {
            this.totalOrders = totalOrders;
            this.statusCounts = statusCounts;
            this.completedRevenue = completedRevenue;
            this.activePipelineValue = activePipelineValue;
            this.totalTests = totalTests;
            this.failedTests = failedTests;
            this.defectRatePct = defectRatePct;
            this.lowStockComponents = lowStockComponents;
        }

        public int getTotalOrders() { return totalOrders; }
        public Map<String, Integer> getStatusCounts() { return statusCounts; }
        public double getCompletedRevenue() { return completedRevenue; }
        public double getActivePipelineValue() { return activePipelineValue; }
        public int getTotalTests() { return totalTests; }
        public int getFailedTests() { return failedTests; }
        public double getDefectRatePct() { return defectRatePct; }
        public List<ComponentItem> getLowStockComponents() { return lowStockComponents; }
    }

    public BomReport calculateBomAndDeficit(List<ComponentItem> specification, int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Количество насосов должно быть больше 0.");
        }

        Map<String, Integer> requiredBySku = new HashMap<String, Integer>();
        List<String> deficitDescriptions = new ArrayList<String>();
        Set<String> deficitSkus = new HashSet<String>();
        double materialsCostPerUnit = 0.0;

        for (ComponentItem item : specification) {
            int totalNeeded = item.getQtyRequired() * quantity;
            requiredBySku.put(item.getSku(), totalNeeded);
            materialsCostPerUnit += item.getQtyRequired() * item.getUnitPrice();

            if (item.getStockQty() < totalNeeded) {
                int shortage = totalNeeded - item.getStockQty();
                deficitSkus.add(item.getSku());
                deficitDescriptions.add(String.format(
                        "%s (%s): нужно %d, на складе %d, дефицит %d",
                        item.getSku(), item.getComponentName(), totalNeeded, item.getStockQty(), shortage
                ));
            }
        }

        return new BomReport(requiredBySku, deficitDescriptions, deficitSkus, round2(materialsCostPerUnit));
    }

    public double calculateOrderCost(Pump pump, int quantity, double hourlyRate, double materialsCostPerUnit) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Количество должно быть больше 0.");
        }
        if (hourlyRate < 0 || materialsCostPerUnit < 0) {
            throw new IllegalArgumentException("Ставка и стоимость материалов не могут быть отрицательными.");
        }
        double unitCost = pump.getBasePrice()
                + pump.getAssemblyHours() * hourlyRate
                + materialsCostPerUnit;
        return round2(quantity * unitCost);
    }

    public List<ProductionOrder> buildProductionQueue(List<ProductionOrder> orders) {
        PriorityQueue<ProductionOrder> queue = new PriorityQueue<ProductionOrder>();
        for (ProductionOrder order : orders) {
            if (ACTIVE_STATUSES.contains(order.getStatus())) {
                queue.offer(order);
            }
        }

        List<ProductionOrder> planned = new ArrayList<ProductionOrder>(queue.size());
        while (!queue.isEmpty()) {
            planned.add(queue.poll());
        }
        return planned;
    }

    public QualityTestResult evaluateQualityTest(Pump pump, int orderId,
                                                 double measuredHead, double measuredFlow,
                                                 boolean isHermetic) {
        if (measuredHead < 0 || measuredFlow < 0) {
            throw new IllegalArgumentException("Измеренные параметры не могут быть отрицательными.");
        }

        double nomHead = pump.getNominalHeadM();
        double nomFlow = pump.getNominalFlowM3h();
        double tol = pump.getTolerancePct();

        double headDevPct = calcDeviationPct(measuredHead, nomHead);
        double flowDevPct = calcDeviationPct(measuredFlow, nomFlow);

        List<String> reasons = new ArrayList<String>();
        if (!isHermetic) {
            reasons.add("нарушена герметичность");
        }
        if (headDevPct > tol) {
            reasons.add(String.format(Locale.US, "отклонение напора %.2f%% > допуска %.2f%%", headDevPct, tol));
        }
        if (flowDevPct > tol) {
            reasons.add(String.format(Locale.US, "отклонение подачи %.2f%% > допуска %.2f%%", flowDevPct, tol));
        }

        boolean passed = reasons.isEmpty();
        String nextStatus = passed ? "COMPLETED" : "REWORK";
        String notes = passed
                ? "Испытания пройдены (ГОСТ 6134-2007). " + pump.getSpecialTestNote()
                : "Несоответствие: " + String.join("; ", reasons) + ". Возврат в цех на доработку.";

        return new QualityTestResult(
                0, orderId, measuredHead, measuredFlow, isHermetic,
                passed, nextStatus, headDevPct, flowDevPct, notes
        );
    }

    public AnalyticsReport computeAnalytics(List<ProductionOrder> orders,
                                            List<QualityTestResult> tests,
                                            List<ComponentItem> components) {
        Map<String, Integer> statusCounts = new HashMap<String, Integer>();
        double completedRevenue = 0.0;
        double activePipelineValue = 0.0;

        for (ProductionOrder o : orders) {
            String st = o.getStatus();
            statusCounts.put(st, statusCounts.containsKey(st) ? statusCounts.get(st) + 1 : 1);
            if ("COMPLETED".equals(st)) {
                completedRevenue += o.getTotalCost();
            } else if (ACTIVE_STATUSES.contains(st) || "TESTING".equals(st)) {
                activePipelineValue += o.getTotalCost();
            }
        }

        int totalTests = tests.size();
        int failedTests = 0;
        for (QualityTestResult t : tests) {
            if (!t.isPassed()) {
                failedTests++;
            }
        }
        double defectRate = totalTests > 0 ? round2((double) failedTests / totalTests * 100.0) : 0.0;

        List<ComponentItem> lowStock = new ArrayList<ComponentItem>();
        for (ComponentItem c : components) {
            if (c.isLowStock()) {
                lowStock.add(c);
            }
        }

        return new AnalyticsReport(
                orders.size(), statusCounts, round2(completedRevenue),
                round2(activePipelineValue), totalTests, failedTests, defectRate, lowStock
        );
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
    private static double calcDeviationPct(double measured, double nominal) {
        BigDecimal m = BigDecimal.valueOf(measured);
        BigDecimal n = BigDecimal.valueOf(nominal);
        return m.subtract(n)
                .abs()
                .multiply(BigDecimal.valueOf(100))
                .divide(n, 2, RoundingMode.HALF_UP)
                .doubleValue();
    }
}