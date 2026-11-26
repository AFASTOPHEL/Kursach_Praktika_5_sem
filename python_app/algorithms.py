import heapq
from typing import Any, Dict, List, Set, Tuple

ACTIVE_STATUSES: Set[str] = {"NEW", "RESERVED", "IN_PRODUCTION", "REWORK"}


def calculate_bom_and_deficit(
    specification: List[Dict[str, Any]],
    quantity: int,
) -> Dict[str, Any]:
    if quantity <= 0:
        raise ValueError("Количество насосов в заказе должно быть больше 0.")

    required_by_sku: Dict[str, int] = {}
    deficit_items: List[Tuple[str, str, int, int, int]] = []
    deficit_skus: Set[str] = set()
    materials_cost_per_unit: float = 0.0

    for item in specification:
        sku = str(item["sku"])
        name = str(item["component_name"])
        qty_per_unit = int(item["qty_required"])
        stock_qty = int(item["stock_qty"])
        unit_price = float(item["unit_price"])

        total_needed = qty_per_unit * quantity
        required_by_sku[sku] = total_needed
        materials_cost_per_unit += qty_per_unit * unit_price

        if stock_qty < total_needed:
            shortage = total_needed - stock_qty
            deficit_items.append((sku, name, total_needed, stock_qty, shortage))
            deficit_skus.add(sku)

    return {
        "required_by_sku": required_by_sku,
        "deficit_items": deficit_items,
        "deficit_skus": deficit_skus,
        "materials_cost_per_unit": round(materials_cost_per_unit, 2),
        "can_produce": len(deficit_skus) == 0,
    }


def calculate_order_cost(
    quantity: int,
    base_price: float,
    assembly_hours: float,
    hourly_rate: float,
    materials_cost_per_unit: float,
) -> float:
    if quantity <= 0:
        raise ValueError("Количество должно быть положительным.")
    if any(float(v) < 0 for v in (base_price, assembly_hours, hourly_rate, materials_cost_per_unit)):
        raise ValueError("Стоимостные и временные параметры не могут быть отрицательными.")

    unit_cost = (
        float(base_price)
        + float(assembly_hours) * float(hourly_rate)
        + float(materials_cost_per_unit)
    )
    return round(quantity * unit_cost, 2)


def build_production_queue(orders: List[Dict[str, Any]]) -> List[Dict[str, Any]]:
    heap: List[Tuple[int, Any, int, Dict[str, Any]]] = []

    for order in orders:
        if order.get("status") in ACTIVE_STATUSES:
            key = (
                int(order["priority"]),
                order["deadline_date"],
                int(order["order_id"]),
                order,
            )
            heapq.heappush(heap, key)

    planned_queue: List[Dict[str, Any]] = []
    while heap:
        _, _, _, order = heapq.heappop(heap)
        planned_queue.append(order)

    return planned_queue


def evaluate_quality_test(
    nominal_head: float,
    nominal_flow: float,
    tolerance_pct: float,
    measured_head: float,
    measured_flow: float,
    is_hermetic: bool,
) -> Dict[str, Any]:
    nom_head = float(nominal_head)
    nom_flow = float(nominal_flow)
    tol = float(tolerance_pct)
    m_head = float(measured_head)
    m_flow = float(measured_flow)

    if nom_head <= 0 or nom_flow <= 0 or tol <= 0:
        raise ValueError("Номинальные параметры и допуск должны быть больше 0.")
    if m_head < 0 or m_flow < 0:
        raise ValueError("Измеренные параметры не могут быть отрицательными.")

    head_dev_pct = round(abs(m_head - nom_head) / nom_head * 100.0, 2)
    flow_dev_pct = round(abs(m_flow - nom_flow) / nom_flow * 100.0, 2)

    reasons: List[str] = []
    if not is_hermetic:
        reasons.append("нарушена герметичность")
    if head_dev_pct > tol:
        reasons.append(
            "отклонение напора {:.2f}% превышает допуск {:.2f}%".format(head_dev_pct, tol)
        )
    if flow_dev_pct > tol:
        reasons.append(
            "отклонение подачи {:.2f}% превышает допуск {:.2f}%".format(flow_dev_pct, tol)
        )

    passed = len(reasons) == 0
    next_status = "COMPLETED" if passed else "REWORK"
    auto_notes = (
        "Испытания пройдены, параметры в пределах допуска ГОСТ 6134-2007."
        if passed
        else "Несоответствие: " + "; ".join(reasons) + ". Возврат в цех на доработку."
    )

    return {
        "passed": passed,
        "next_status": next_status,
        "head_deviation_pct": head_dev_pct,
        "flow_deviation_pct": flow_dev_pct,
        "reasons": reasons,
        "auto_notes": auto_notes,
    }


def compute_production_analytics(
    orders: List[Dict[str, Any]],
    tests: List[Dict[str, Any]],
    components: List[Dict[str, Any]],
) -> Dict[str, Any]:
    status_counts: Dict[str, int] = {}
    completed_revenue = 0.0
    active_pipeline_value = 0.0

    for order in orders:
        status = str(order["status"])
        cost = float(order["total_cost"])
        status_counts[status] = status_counts.get(status, 0) + 1

        if status == "COMPLETED":
            completed_revenue += cost
        elif status in ACTIVE_STATUSES or status == "TESTING":
            active_pipeline_value += cost

    total_tests = len(tests)
    failed_tests = sum(1 for t in tests if not bool(t["passed"]))
    defect_rate_pct = round((failed_tests / total_tests) * 100.0, 2) if total_tests > 0 else 0.0

    low_stock: List[Tuple[str, str, int, int]] = []
    for comp in components:
        stock = int(comp["stock_qty"])
        min_stock = int(comp["min_stock_qty"])
        if stock <= min_stock:
            low_stock.append((str(comp["sku"]), str(comp["component_name"]), stock, min_stock))

    return {
        "total_orders": len(orders),
        "status_counts": status_counts,
        "completed_revenue": round(completed_revenue, 2),
        "active_pipeline_value": round(active_pipeline_value, 2),
        "total_tests": total_tests,
        "failed_tests": failed_tests,
        "defect_rate_pct": defect_rate_pct,
        "low_stock_components": low_stock,
    }