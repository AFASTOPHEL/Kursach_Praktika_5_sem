from datetime import date
from typing import Any, Dict, List, Optional, Tuple

import psycopg2
from psycopg2.extras import RealDictCursor

from algorithms import (
    calculate_bom_and_deficit,
    calculate_order_cost,
    evaluate_quality_test,
)
from config import DB_CONFIG, DEFAULT_ASSEMBLER_RATE


def get_connection():
    """Открывает соединение с PostgreSQL."""
    return psycopg2.connect(**DB_CONFIG)


def fetch_all(query: str, params: Tuple[Any, ...] = ()) -> List[Dict[str, Any]]:
    with get_connection() as conn:
        with conn.cursor(cursor_factory=RealDictCursor) as cur:
            cur.execute(query, params)
            return [dict(row) for row in cur.fetchall()]


def fetch_one(query: str, params: Tuple[Any, ...] = ()) -> Optional[Dict[str, Any]]:
    with get_connection() as conn:
        with conn.cursor(cursor_factory=RealDictCursor) as cur:
            cur.execute(query, params)
            row = cur.fetchone()
            return dict(row) if row else None


def get_clients() -> List[Dict[str, Any]]:
    return fetch_all("SELECT client_id, company_name, inn, contact_person FROM clients ORDER BY client_id;")


def get_employees(role: Optional[str] = None) -> List[Dict[str, Any]]:
    if role:
        return fetch_all(
            "SELECT employee_id, full_name, role, department, hourly_rate "
            "FROM employees WHERE role = %s ORDER BY employee_id;",
            (role,),
        )
    return fetch_all("SELECT employee_id, full_name, role, department, hourly_rate FROM employees ORDER BY employee_id;")


def get_pump_models() -> List[Dict[str, Any]]:
    return fetch_all("SELECT * FROM pump_models ORDER BY model_id;")


def get_components() -> List[Dict[str, Any]]:
    return fetch_all("SELECT * FROM components ORDER BY component_id;")


def get_specification(model_id: int) -> List[Dict[str, Any]]:
    return fetch_all(
        """
        SELECT c.component_id, c.sku, c.component_name, c.category,
               ps.qty_required, c.stock_qty, c.min_stock_qty, c.unit_price
        FROM pump_specifications ps
        JOIN components c ON c.component_id = ps.component_id
        WHERE ps.model_id = %s
        ORDER BY c.component_id;
        """,
        (model_id,),
    )


def get_orders() -> List[Dict[str, Any]]:
    return fetch_all(
        """
        SELECT po.order_id, po.client_id, c.company_name,
               po.model_id, pm.article, pm.model_name, pm.pump_type,
               po.quantity, po.priority, po.order_date, po.deadline_date,
               po.status, po.total_cost,
               mgr.full_name AS manager_name,
               COALESCE(asm.full_name, 'Не назначен') AS assembler_name
        FROM production_orders po
        JOIN clients c ON c.client_id = po.client_id
        JOIN pump_models pm ON pm.model_id = po.model_id
        JOIN employees mgr ON mgr.employee_id = po.manager_id
        LEFT JOIN employees asm ON asm.employee_id = po.assembler_id
        ORDER BY po.order_id;
        """
    )


def get_quality_tests() -> List[Dict[str, Any]]:
    return fetch_all(
        """
        SELECT qt.test_id, qt.order_id, e.full_name AS inspector_name,
               qt.test_date, qt.measured_head_m, qt.measured_flow_m3h,
               qt.is_hermetic, qt.passed, qt.notes
        FROM quality_tests qt
        JOIN employees e ON e.employee_id = qt.inspector_id
        ORDER BY qt.test_date DESC;
        """
    )


def create_order(
    client_id: int,
    model_id: int,
    manager_id: int,
    quantity: int,
    priority: int,
    deadline_date: date,
) -> Tuple[int, float]:
    today = date.today()
    if deadline_date < today:
        raise ValueError("Дата дедлайна не может быть раньше сегодняшнего дня.")

    model = fetch_one("SELECT * FROM pump_models WHERE model_id = %s;", (model_id,))
    if not model:
        raise ValueError("Модель насоса не найдена.")

    spec = get_specification(model_id)
    bom = calculate_bom_and_deficit(spec, quantity)
    total_cost = calculate_order_cost(
        quantity=quantity,
        base_price=float(model["base_price"]),
        assembly_hours=float(model["assembly_hours"]),
        hourly_rate=DEFAULT_ASSEMBLER_RATE,
        materials_cost_per_unit=bom["materials_cost_per_unit"],
    )

    with get_connection() as conn:
        with conn.cursor() as cur:
            cur.execute(
                """
                INSERT INTO production_orders
                    (client_id, model_id, manager_id, quantity, priority,
                     order_date, deadline_date, status, total_cost)
                VALUES (%s, %s, %s, %s, %s, %s, %s, 'NEW', %s)
                RETURNING order_id;
                """,
                (client_id, model_id, manager_id, quantity, priority, today, deadline_date, total_cost),
            )
            order_id = int(cur.fetchone()[0])
        conn.commit()

    return order_id, total_cost


def reserve_and_start_order(order_id: int, assembler_id: int) -> Tuple[bool, Dict[str, Any]]:
    conn = get_connection()
    try:
        with conn.cursor(cursor_factory=RealDictCursor) as cur:
            cur.execute(
                """
                SELECT po.order_id, po.model_id, po.quantity, po.status,
                       pm.base_price, pm.assembly_hours
                FROM production_orders po
                JOIN pump_models pm ON pm.model_id = po.model_id
                WHERE po.order_id = %s
                FOR UPDATE;
                """,
                (order_id,),
            )
            order = cur.fetchone()
            if not order:
                raise ValueError("Заказ с ID {} не найден.".format(order_id))
            if order["status"] != "NEW":
                raise ValueError(
                    "Резервировать можно только заказ со статусом NEW (текущий: {}).".format(order["status"])
                )

            cur.execute(
                "SELECT employee_id, hourly_rate FROM employees WHERE employee_id = %s AND role = 'ASSEMBLER';",
                (assembler_id,),
            )
            assembler = cur.fetchone()
            if not assembler:
                raise ValueError("Сотрудник с ID {} не является мастером сборки (ASSEMBLER).".format(assembler_id))

            cur.execute(
                """
                SELECT c.component_id, c.sku, c.component_name,
                       ps.qty_required, c.stock_qty, c.unit_price
                FROM pump_specifications ps
                JOIN components c ON c.component_id = ps.component_id
                WHERE ps.model_id = %s
                FOR UPDATE;
                """,
                (order["model_id"],),
            )
            spec = [dict(row) for row in cur.fetchall()]
            bom = calculate_bom_and_deficit(spec, int(order["quantity"]))

            if not bom["can_produce"]:
                conn.rollback()
                return False, bom

            for item in spec:
                deduct = int(item["qty_required"]) * int(order["quantity"])
                cur.execute(
                    "UPDATE components SET stock_qty = stock_qty - %s WHERE component_id = %s;",
                    (deduct, item["component_id"]),
                )
            updated_cost = calculate_order_cost(
                quantity=int(order["quantity"]),
                base_price=float(order["base_price"]),
                assembly_hours=float(order["assembly_hours"]),
                hourly_rate=float(assembler["hourly_rate"]),
                materials_cost_per_unit=bom["materials_cost_per_unit"],
            )

            cur.execute(
                """
                UPDATE production_orders
                SET status = 'IN_PRODUCTION', assembler_id = %s, total_cost = %s
                WHERE order_id = %s;
                """,
                (assembler_id, updated_cost, order_id),
            )
        conn.commit()
        bom["updated_cost"] = updated_cost
        return True, bom
    except Exception:
        conn.rollback()
        raise
    finally:
        conn.close()


def run_quality_inspection(
    order_id: int,
    inspector_id: int,
    measured_head: float,
    measured_flow: float,
    is_hermetic: bool,
    extra_notes: str = "",
) -> Dict[str, Any]:
    conn = get_connection()
    try:
        with conn.cursor(cursor_factory=RealDictCursor) as cur:
            cur.execute(
                """
                SELECT po.order_id, po.status,
                       pm.nominal_head_m, pm.nominal_flow_m3h, pm.tolerance_pct
                FROM production_orders po
                JOIN pump_models pm ON pm.model_id = po.model_id
                WHERE po.order_id = %s
                FOR UPDATE;
                """,
                (order_id,),
            )
            order = cur.fetchone()
            if not order:
                raise ValueError("Заказ с ID {} не найден.".format(order_id))

            result = evaluate_quality_test(
                nominal_head=float(order["nominal_head_m"]),
                nominal_flow=float(order["nominal_flow_m3h"]),
                tolerance_pct=float(order["tolerance_pct"]),
                measured_head=measured_head,
                measured_flow=measured_flow,
                is_hermetic=is_hermetic,
            )

            notes = result["auto_notes"]
            if extra_notes.strip():
                notes = notes + " Примечание: " + extra_notes.strip()

            cur.execute(
                """
                INSERT INTO quality_tests
                    (order_id, inspector_id, measured_head_m, measured_flow_m3h,
                     is_hermetic, passed, notes)
                VALUES (%s, %s, %s, %s, %s, %s, %s)
                RETURNING test_id;
                """,
                (
                    order_id,
                    inspector_id,
                    measured_head,
                    measured_flow,
                    is_hermetic,
                    result["passed"],
                    notes,
                ),
            )
            test_id = int(cur.fetchone()["test_id"])

            cur.execute(
                "UPDATE production_orders SET status = %s WHERE order_id = %s;",
                (result["next_status"], order_id),
            )
        conn.commit()
        result["test_id"] = test_id
        result["notes"] = notes
        return result
    except Exception:
        conn.rollback()
        raise
    finally:
        conn.close()