package com.pumpfactory.model;

public abstract class Pump {
    private final int modelId;
    private final String article;
    private final String modelName;
    private final String pumpType;
    private final double nominalHeadM;
    private final double nominalFlowM3h;
    private final double powerKw;
    private final double assemblyHours;
    private final double basePrice;
    private final double tolerancePct;

    protected Pump(int modelId, String article, String modelName, String pumpType,
                   double nominalHeadM, double nominalFlowM3h, double powerKw,
                   double assemblyHours, double basePrice, double tolerancePct) {
        this.modelId = modelId;
        this.article = article;
        this.modelName = modelName;
        this.pumpType = pumpType;
        this.nominalHeadM = nominalHeadM;
        this.nominalFlowM3h = nominalFlowM3h;
        this.powerKw = powerKw;
        this.assemblyHours = assemblyHours;
        this.basePrice = basePrice;
        this.tolerancePct = tolerancePct;
    }

    public abstract double getTypicalEfficiency();

    public abstract String getSpecialTestNote();

    public double calculateHydraulicPowerKw() {
        double raw = (1000.0 * 9.81 * nominalFlowM3h * nominalHeadM) / 3600000.0;
        return Math.round(raw * 100.0) / 100.0;
    }

    public double calculateEstimatedShaftPowerKw() {
        double raw = calculateHydraulicPowerKw() / getTypicalEfficiency();
        return Math.round(raw * 100.0) / 100.0;
    }

    public int getModelId() { return modelId; }
    public String getArticle() { return article; }
    public String getModelName() { return modelName; }
    public String getPumpType() { return pumpType; }
    public double getNominalHeadM() { return nominalHeadM; }
    public double getNominalFlowM3h() { return nominalFlowM3h; }
    public double getPowerKw() { return powerKw; }
    public double getAssemblyHours() { return assemblyHours; }
    public double getBasePrice() { return basePrice; }
    public double getTolerancePct() { return tolerancePct; }
}