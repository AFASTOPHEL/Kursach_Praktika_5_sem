package com.pumpfactory;

import com.pumpfactory.model.CentrifugalPump;
import com.pumpfactory.model.ComponentItem;
import com.pumpfactory.model.ProductionOrder;
import com.pumpfactory.model.Pump;
import com.pumpfactory.model.PumpFactory;
import com.pumpfactory.model.QualityTestResult;
import com.pumpfactory.model.ScrewPump;
import com.pumpfactory.model.SubmersiblePump;
import com.pumpfactory.service.ProductionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ProductionServiceTest {
    private ProductionService service;
    private Pump centrifugal;
    private List<ComponentItem> sampleSpec;

    @BeforeEach
    void setUp() {
        service = new ProductionService();
        centrifugal = PumpFactory.createPump(
                1, "PMP-K80", "К 80-65-160", "CENTRIFUGAL",
                32.0, 50.0, 7.5, 12.0, 25000.0, 5.0
        );
        sampleSpec = Arrays.asList(
                new ComponentItem(1, "CMP-BODY-CI", "Корпус чугунный", "Корпусные", 10, 5, 14500.0, 1),
                new ComponentItem(2, "CMP-BEAR-6308", "Подшипник 6308", "Механика", 7, 5, 1400.0, 2)
        );
    }

    @Test
    void testFactoryAndPolymorphism() {
        Pump sub = PumpFactory.createPump(2, "PMP-ECV6", "ЭЦВ 6-10-80", "SUBMERSIBLE", 80, 10, 4, 10, 22000, 4);
        Pump screw = PumpFactory.createPump(3, "PMP-1V20", "1В 20/5", "SCREW", 50, 20, 5.5, 16, 35000, 6);

        assertTrue(centrifugal instanceof CentrifugalPump);
        assertTrue(sub instanceof SubmersiblePump);
        assertTrue(screw instanceof ScrewPump);
        assertNotEquals(centrifugal.getTypicalEfficiency(), sub.getTypicalEfficiency());
        assertEquals(4.36, centrifugal.calculateHydraulicPowerKw(), 0.01);
        assertTrue(sub.getSpecialTestNote().contains("изоляции"));
    }

    @Test
    void testBomSufficientStock() {
        ProductionService.BomReport report = service.calculateBomAndDeficit(sampleSpec, 3);
        assertTrue(report.canProduce());
        assertEquals(6, report.getRequiredBySku().get("CMP-BEAR-6308").intValue());
        assertEquals(17300.0, report.getMaterialsCostPerUnit(), 0.01);
    }

    @Test
    void testBomDetectsDeficit() {
        ProductionService.BomReport report = service.calculateBomAndDeficit(sampleSpec, 5);
        assertFalse(report.canProduce());
        assertTrue(report.getDeficitSkus().contains("CMP-BEAR-6308"));
        assertEquals(1, report.getDeficitDescriptions().size());
    }

    @Test
    void testOrderCostMatchesFormula() {
        // 4 * (25000 + 12 * 850 + 62400) = 390400.0
        double cost = service.calculateOrderCost(centrifugal, 4, 850.0, 62400.0);
        assertEquals(390400.0, cost, 0.01);
    }

    @Test
    void testProductionQueueOrderingAndFiltering() {
        List<ProductionOrder> orders = Arrays.asList(
                new ProductionOrder(10, "A", 1, "M1", 1, 2, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 1), "NEW", 100, "S1"),
                new ProductionOrder(11, "B", 1, "M1", 1, 1, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 15), "IN_PRODUCTION", 100, "S1"),
                new ProductionOrder(12, "C", 1, "M1", 1, 1, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 5), "REWORK", 100, "S1"),
                new ProductionOrder(13, "D", 1, "M1", 1, 1, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 20), "COMPLETED", 100, "S1")
        );

        List<ProductionOrder> queue = service.buildProductionQueue(orders);
        assertEquals(3, queue.size());
        assertEquals(12, queue.get(0).getOrderId());
        assertEquals(11, queue.get(1).getOrderId());
        assertEquals(10, queue.get(2).getOrderId());
    }

    @Test
    void testQualityTestPassed() {
        QualityTestResult res = service.evaluateQualityTest(centrifugal, 1, 31.8, 49.6, true);
        assertTrue(res.isPassed());
        assertEquals("COMPLETED", res.getNextStatus());
        assertEquals(0.63, res.getHeadDeviationPct(), 0.01);
    }

    @Test
    void testQualityTestFailedTriggersRework() {
        QualityTestResult res = service.evaluateQualityTest(centrifugal, 5, 28.4, 44.5, false);
        assertFalse(res.isPassed());
        assertEquals("REWORK", res.getNextStatus());
        assertTrue(res.getNotes().contains("герметичность"));
    }

    @Test
    void testAnalyticsCalculation() {
        List<ProductionOrder> orders = Arrays.asList(
                new ProductionOrder(1, "A", 1, "M1", 1, 1, LocalDate.now(), LocalDate.now().plusDays(5), "COMPLETED", 100000.0, "S1"),
                new ProductionOrder(2, "B", 1, "M1", 1, 1, LocalDate.now(), LocalDate.now().plusDays(5), "REWORK", 50000.0, "S1")
        );
        List<QualityTestResult> tests = Arrays.asList(
                new QualityTestResult(1, 1, 32, 50, true, true, "COMPLETED", 0, 0, "ok"),
                new QualityTestResult(2, 2, 28, 40, false, false, "REWORK", 12, 20, "fail")
        );
        List<ComponentItem> comps = Collections.singletonList(
                new ComponentItem(1, "SKU-1", "Деталь", "Кат", 3, 5, 100.0, 0)
        );

        ProductionService.AnalyticsReport report = service.computeAnalytics(orders, tests, comps);
        assertEquals(100000.0, report.getCompletedRevenue(), 0.01);
        assertEquals(50000.0, report.getActivePipelineValue(), 0.01);
        assertEquals(50.0, report.getDefectRatePct(), 0.01);
        assertEquals(1, report.getLowStockComponents().size());
    }
}