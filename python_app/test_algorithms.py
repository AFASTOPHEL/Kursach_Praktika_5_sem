from datetime import date
from decimal import Decimal
import unittest

from algorithms import (
    build_production_queue,
    calculate_bom_and_deficit,
    calculate_order_cost,
    compute_production_analytics,
    evaluate_quality_test,
)


class TestPumpFactoryAlgorithms(unittest.TestCase):
    def setUp(self):
        self.sample_spec = [
            {
                "sku": "CMP-BODY-CI",
                "component_name": "Корпус чугунный",
                "qty_required": 1,
                "stock_qty": 10,
                "unit_price": Decimal("14500.00"),
            },
            {
                "sku": "CMP-BEAR-6308",
                "component_name": "Подшипниковый узел",
                "qty_required": 2,
                "stock_qty": 7,
                "unit_price": Decimal("1400.00"),
            },
        ]

    def test_bom_sufficient_stock(self):
        res = calculate_bom_and_deficit(self.sample_spec, quantity=3)
        self.assertTrue(res["can_produce"])
        self.assertEqual(res["deficit_items"], [])
        self.assertEqual(res["deficit_skus"], set())
        self.assertEqual(res["required_by_sku"]["CMP-BEAR-6308"], 6)
        self.assertEqual(res["materials_cost_per_unit"], 17300.0)

    def test_bom_detects_deficit(self):
        res = calculate_bom_and_deficit(self.sample_spec, quantity=5)
        self.assertFalse(res["can_produce"])
        self.assertEqual(res["deficit_skus"], {"CMP-BEAR-6308"})
        # Нужно 10, на складе 7 -> дефицит 3
        self.assertEqual(res["deficit_items"][0][4], 3)

    def test_bom_invalid_quantity(self):
        with self.assertRaises(ValueError):
            calculate_bom_and_deficit(self.sample_spec, quantity=0)

    def test_calculate_order_cost_exact_formula(self):
        # 4 * (25000 + 12 * 850 + 62400) = 4 * 97600 = 390400.0
        cost = calculate_order_cost(
            quantity=4,
            base_price=Decimal("25000.00"),
            assembly_hours=Decimal("12.0"),
            hourly_rate=Decimal("850.00"),
            materials_cost_per_unit=62400.0,
        )
        self.assertEqual(cost, 390400.0)

    def test_production_queue_priority_and_filtering(self):
        orders = [
            {"order_id": 10, "priority": 2, "deadline_date": date(2026, 12, 1), "status": "NEW"},
            {"order_id": 11, "priority": 1, "deadline_date": date(2026, 12, 15), "status": "IN_PRODUCTION"},
            {"order_id": 12, "priority": 1, "deadline_date": date(2026, 12, 5), "status": "REWORK"},
            {"order_id": 13, "priority": 1, "deadline_date": date(2026, 11, 20), "status": "COMPLETED"},
        ]
        queue = build_production_queue(orders)
        ids = [o["order_id"] for o in queue]
        self.assertEqual(ids, [12, 11, 10])

    def test_quality_test_passed(self):
        res = evaluate_quality_test(
            nominal_head=80.0,
            nominal_flow=10.0,
            tolerance_pct=4.0,
            measured_head=81.2,
            measured_flow=10.1,
            is_hermetic=True,
        )
        self.assertTrue(res["passed"])
        self.assertEqual(res["next_status"], "COMPLETED")
        self.assertEqual(res["head_deviation_pct"], 1.5)
        self.assertEqual(res["flow_deviation_pct"], 1.0)

    def test_quality_test_failed_multiple_reasons(self):
        res = evaluate_quality_test(
            nominal_head=32.0,
            nominal_flow=50.0,
            tolerance_pct=5.0,
            measured_head=28.4,
            measured_flow=44.5,
            is_hermetic=False,
        )
        self.assertFalse(res["passed"])
        self.assertEqual(res["next_status"], "REWORK")
        self.assertEqual(len(res["reasons"]), 3)

    def test_analytics_calculations(self):
        orders = [
            {"status": "COMPLETED", "total_cost": Decimal("100000.00")},
            {"status": "IN_PRODUCTION", "total_cost": Decimal("50000.00")},
            {"status": "REWORK", "total_cost": Decimal("25000.00")},
        ]
        tests = [{"passed": True}, {"passed": False}, {"passed": True}, {"passed": True}]
        components = [
            {"sku": "A1", "component_name": "Деталь 1", "stock_qty": 3, "min_stock_qty": 5},
            {"sku": "A2", "component_name": "Деталь 2", "stock_qty": 20, "min_stock_qty": 5},
        ]
        report = compute_production_analytics(orders, tests, components)
        self.assertEqual(report["completed_revenue"], 100000.0)
        self.assertEqual(report["active_pipeline_value"], 75000.0)
        self.assertEqual(report["defect_rate_pct"], 25.0)
        self.assertEqual(len(report["low_stock_components"]), 1)

    def test_analytics_empty_data(self):
        report = compute_production_analytics([], [], [])
        self.assertEqual(report["defect_rate_pct"], 0.0)
        self.assertEqual(report["total_orders"], 0)


if __name__ == "__main__":
    unittest.main(verbosity=2)