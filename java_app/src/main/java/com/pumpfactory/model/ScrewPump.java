package com.pumpfactory.model;

public class ScrewPump extends Pump {
    public ScrewPump(int modelId, String article, String modelName,
                     double nominalHeadM, double nominalFlowM3h, double powerKw,
                     double assemblyHours, double basePrice, double tolerancePct) {
        super(modelId, article, modelName, "SCREW",
              nominalHeadM, nominalFlowM3h, powerKw, assemblyHours, basePrice, tolerancePct);
    }

    @Override
    public double getTypicalEfficiency() {
        return 0.72;
    }

    @Override
    public String getSpecialTestNote() {
        return "Контроль объёмного КПД винтовой пары и отсутствия сухого хода эластомера статора.";
    }
}