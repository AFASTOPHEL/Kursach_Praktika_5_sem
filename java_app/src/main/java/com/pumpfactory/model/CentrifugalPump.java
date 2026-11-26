package com.pumpfactory.model;

public class CentrifugalPump extends Pump {
    public CentrifugalPump(int modelId, String article, String modelName,
                           double nominalHeadM, double nominalFlowM3h, double powerKw,
                           double assemblyHours, double basePrice, double tolerancePct) {
        super(modelId, article, modelName, "CENTRIFUGAL",
              nominalHeadM, nominalFlowM3h, powerKw, assemblyHours, basePrice, tolerancePct);
    }

    @Override
    public double getTypicalEfficiency() {
        return 0.78;
    }

    @Override
    public String getSpecialTestNote() {
        return "Проверка кавитационного запаса (NPSH) и балансировки рабочего колеса.";
    }
}