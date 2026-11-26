package com.pumpfactory.model;

public final class PumpFactory {
    private PumpFactory() {}

    public static Pump createPump(int modelId, String article, String modelName, String pumpType,
                                  double nominalHeadM, double nominalFlowM3h, double powerKw,
                                  double assemblyHours, double basePrice, double tolerancePct) {
        if (pumpType == null) {
            throw new IllegalArgumentException("Тип насоса не может быть null.");
        }
        switch (pumpType.toUpperCase()) {
            case "CENTRIFUGAL":
                return new CentrifugalPump(modelId, article, modelName, nominalHeadM,
                        nominalFlowM3h, powerKw, assemblyHours, basePrice, tolerancePct);
            case "SUBMERSIBLE":
                return new SubmersiblePump(modelId, article, modelName, nominalHeadM,
                        nominalFlowM3h, powerKw, assemblyHours, basePrice, tolerancePct);
            case "SCREW":
                return new ScrewPump(modelId, article, modelName, nominalHeadM,
                        nominalFlowM3h, powerKw, assemblyHours, basePrice, tolerancePct);
            default:
                throw new IllegalArgumentException("Неизвестный тип насоса: " + pumpType);
        }
    }
}