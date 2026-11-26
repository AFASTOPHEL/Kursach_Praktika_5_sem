package com.pumpfactory.model;

public class SubmersiblePump extends Pump {
    public SubmersiblePump(int modelId, String article, String modelName,
                           double nominalHeadM, double nominalFlowM3h, double powerKw,
                           double assemblyHours, double basePrice, double tolerancePct) {
        super(modelId, article, modelName, "SUBMERSIBLE",
              nominalHeadM, nominalFlowM3h, powerKw, assemblyHours, basePrice, tolerancePct);
    }

    @Override
    public double getTypicalEfficiency() {
        return 0.68;
    }

    @Override
    public String getSpecialTestNote() {
        return "Проверка сопротивления изоляции погружного двигателя (>= 5 МОм) и обратного клапана.";
    }
}