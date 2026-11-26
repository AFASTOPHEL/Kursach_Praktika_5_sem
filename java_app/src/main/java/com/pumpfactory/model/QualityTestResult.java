package com.pumpfactory.model;

public class QualityTestResult {
    private final int testId;
    private final int orderId;
    private final double measuredHeadM;
    private final double measuredFlowM3h;
    private final boolean hermetic;
    private final boolean passed;
    private final String nextStatus;
    private final double headDeviationPct;
    private final double flowDeviationPct;
    private final String notes;

    public QualityTestResult(int testId, int orderId, double measuredHeadM, double measuredFlowM3h,
                             boolean hermetic, boolean passed, String nextStatus,
                             double headDeviationPct, double flowDeviationPct, String notes) {
        this.testId = testId;
        this.orderId = orderId;
        this.measuredHeadM = measuredHeadM;
        this.measuredFlowM3h = measuredFlowM3h;
        this.hermetic = hermetic;
        this.passed = passed;
        this.nextStatus = nextStatus;
        this.headDeviationPct = headDeviationPct;
        this.flowDeviationPct = flowDeviationPct;
        this.notes = notes;
    }

    public int getTestId() { return testId; }
    public int getOrderId() { return orderId; }
    public double getMeasuredHeadM() { return measuredHeadM; }
    public double getMeasuredFlowM3h() { return measuredFlowM3h; }
    public boolean isHermetic() { return hermetic; }
    public boolean isPassed() { return passed; }
    public String getNextStatus() { return nextStatus; }
    public double getHeadDeviationPct() { return headDeviationPct; }
    public double getFlowDeviationPct() { return flowDeviationPct; }
    public String getNotes() { return notes; }
}