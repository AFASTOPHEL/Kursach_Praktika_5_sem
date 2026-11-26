from datetime import datetime
import db
from algorithms import build_production_queue, calculate_bom_and_deficit, compute_production_analytics


def input_int(prompt: str) -> int:
    while True:
        raw = input(prompt).strip()
        try:
            return int(raw)
        except ValueError:
            print("Введите целое число.")


def input_float(prompt: str) -> float:
    while True:
        raw = input(prompt).strip().replace(",", ".")
        try:
            return float(raw)
        except ValueError:
            print("Введите число (например, 32.5).")


def input_yes_no(prompt: str) -> bool:
    while True:
        raw = input(prompt + " (y/n): ").strip().lower()
        if raw in ("y", "yes", "д", "да", "1"):
            return True
        if raw in ("n", "no", "н", "нет", "0"):
            return False
        print("Введите y (да) или n (нет).")


def handle_catalog_and_bom() -> None:
    models = db.get_pump_models()
    print("\n--- Каталог насосного оборудования ---")
    print("{:<3} {:<10} {:<38} {:<12} {:>7} {:>7} {:>8}".format(
        "ID", "Артикул", "Модель", "Тип", "Напор", "Подача", "Допуск%"
    ))
    for m in models:
        print("{:<3} {:<10} {:<38} {:<12} {:>7.1f} {:>7.1f} {:>8.1f}".format(
            m["model_id"], m["article"], m["model_name"][:38],
            m["pump_type"], float(m["nominal_head_m"]),
            float(m["nominal_flow_m3h"]), float(m["tolerance_pct"])
        ))

    model_id = input_int("\nID модели для расчёта комплектации (0 - назад): ")
    if model_id == 0:
        return

    spec = db.get_specification(model_id)
    if not spec:
        print("Спецификация для этой модели не задана.")
        return

    qty = input_int("Количество единиц: ")
    bom = calculate_bom_and_deficit(spec, qty)
    print("\nПотребность в комплектующих на {} шт.:".format(qty))
    for item in spec:
        need = int(item["qty_required"]) * qty
        print("  - {:<14} {:<40} | нужно: {:>3} | склад: {:>3} | цена: {:>9.2f}".format(
            item["sku"], item["component_name"][:40], need, item["stock_qty"], float(item["unit_price"])
        ))
    print("Стоимость комплектующих на 1 шт.: {:.2f} руб.".format(bom["materials_cost_per_unit"]))
    if bom["can_produce"]:
        print("Наличие на складе: достаточно для запуска.")
    else:
        print("Наличие на складе: не хватает позиций:")
        for sku, name, need, stock, short in bom["deficit_items"]:
            print("  * {} ({}): нужно {}, на складе {}, дефицит {}".format(
                sku, name, need, stock, short
            ))


def handle_production_queue() -> None:
    orders = db.get_orders()
    queue = build_production_queue(orders)
    print("\n--- Очередь производственных заказов ---")
    if not queue:
        print("Активных заказов нет.")
        return

    print("{:<4} {:<4} {:<12} {:<14} {:<26} {:>4} {:>12} {:<22}".format(
        "ID", "Пр.", "Срок", "Статус", "Модель", "Шт.", "Сумма, руб.", "Мастер"
    ))
    for o in queue:
        print("{:<4} {:<4} {:<12} {:<14} {:<26} {:>4} {:>12.2f} {:<22}".format(
            o["order_id"], o["priority"], str(o["deadline_date"]), o["status"],
            o["model_name"][:26], o["quantity"], float(o["total_cost"]), o["assembler_name"][:22]
        ))


def handle_create_order() -> None:
    print("\n--- Новый производственный заказ ---")
    print("Заказчики:")
    for c in db.get_clients():
        print("  [{}] {} (ИНН: {})".format(c["client_id"], c["company_name"], c["inn"]))
    client_id = input_int("ID заказчика: ")

    print("\nМодели:")
    for m in db.get_pump_models():
        print("  [{}] {} ({})".format(m["model_id"], m["model_name"], m["article"]))
    model_id = input_int("ID модели: ")

    print("\nМенеджеры:")
    for mgr in db.get_employees("MANAGER"):
        print("  [{}] {}".format(mgr["employee_id"], mgr["full_name"]))
    manager_id = input_int("ID менеджера: ")

    quantity = input_int("Количество: ")
    priority = input_int("Приоритет (1 - высокий, 2 - средний, 3 - низкий): ")
    if priority not in (1, 2, 3):
        print("Приоритет должен быть от 1 до 3.")
        return

    deadline_str = input("Срок сдачи (ГГГГ-ММ-ДД): ").strip()
    try:
        deadline_dt = datetime.strptime(deadline_str, "%Y-%m-%d").date()
        order_id, total_cost = db.create_order(
            client_id, model_id, manager_id, quantity, priority, deadline_dt
        )
        print("Заказ #{} создан (статус NEW). Расчётная сумма: {:.2f} руб.".format(
            order_id, total_cost
        ))
    except Exception as exc:
        print("Ошибка:", exc)


def handle_reserve_order() -> None:
    print("\n--- Запуск заказа в сборку ---")
    new_orders = [o for o in db.get_orders() if o["status"] == "NEW"]
    if not new_orders:
        print("Нет новых заказов для запуска.")
        return

    for o in new_orders:
        print("  [#{}] {} — {} ({} шт., срок {})".format(
            o["order_id"], o["company_name"], o["model_name"], o["quantity"], o["deadline_date"]
        ))

    order_id = input_int("ID заказа: ")
    print("\nМастера сборки:")
    for asm in db.get_employees("ASSEMBLER"):
        print("  [{}] {} ({} руб/ч)".format(asm["employee_id"], asm["full_name"], asm["hourly_rate"]))
    assembler_id = input_int("ID мастера: ")

    try:
        success, bom = db.reserve_and_start_order(order_id, assembler_id)
        if success:
            print("Комплектующие списаны, заказ #{} передан в цех.".format(order_id))
            print("Итоговая сумма: {:.2f} руб.".format(bom["updated_cost"]))
        else:
            print("Запуск невозможен — дефицит на складе:")
            for sku, name, need, stock, short in bom["deficit_items"]:
                print("  * {} ({}): нужно {}, на складе {}, дефицит {}".format(
                    sku, name, need, stock, short
                ))
    except Exception as exc:
        print("Ошибка:", exc)


def handle_quality_inspection() -> None:
    print("\n--- Регистрация испытаний ОТК ---")
    candidates = [o for o in db.get_orders() if o["status"] in ("IN_PRODUCTION", "TESTING", "REWORK")]
    if not candidates:
        print("Нет заказов для проверки.")
        return

    for o in candidates:
        print("  [#{}] {} | {} | {}".format(
            o["order_id"], o["company_name"], o["status"], o["model_name"]
        ))
    order_id = input_int("ID заказа: ")

    print("\nИнженеры ОТК:")
    for qa in db.get_employees("QA_ENGINEER"):
        print("  [{}] {}".format(qa["employee_id"], qa["full_name"]))
    inspector_id = input_int("ID инженера ОТК: ")

    measured_head = input_float("Фактический напор (м): ")
    measured_flow = input_float("Фактическая подача (м3/ч): ")
    is_hermetic = input_yes_no("Герметичность в норме?")
    extra_notes = input("Комментарий (Enter — пропустить): ")

    try:
        res = db.run_quality_inspection(
            order_id, inspector_id, measured_head, measured_flow, is_hermetic, extra_notes
        )
        verdict = "ГОДЕН (COMPLETED)" if res["passed"] else "НА ДОРАБОТКУ (REWORK)"
        print("\nПротокол #{}: {}".format(res["test_id"], verdict))
        print("Отклонение напора: {:.2f}% | подачи: {:.2f}%".format(
            res["head_deviation_pct"], res["flow_deviation_pct"]
        ))
        print("Заключение: {}".format(res["notes"]))
    except Exception as exc:
        print("Ошибка:", exc)


def handle_warehouse() -> None:
    print("\n--- Склад комплектующих ---")
    print("{:<14} {:<42} {:>6} {:>6} {:>10} {:<10}".format(
        "Артикул", "Наименование", "Склад", "Мин.", "Цена", "Статус"
    ))
    for c in db.get_components():
        flag = "Дозаказ" if int(c["stock_qty"]) <= int(c["min_stock_qty"]) else "В норме"
        print("{:<14} {:<42} {:>6} {:>6} {:>10.2f} {:<10}".format(
            c["sku"], c["component_name"][:42], c["stock_qty"],
            c["min_stock_qty"], float(c["unit_price"]), flag
        ))


def handle_analytics() -> None:
    report = compute_production_analytics(
        db.get_orders(), db.get_quality_tests(), db.get_components()
    )
    print("\n--- Сводный отчёт по производству ---")
    print("Всего заказов:              {}".format(report["total_orders"]))
    print("По статусам:                {}".format(report["status_counts"]))
    print("Выполнено на сумму:         {:.2f} руб.".format(report["completed_revenue"]))
    print("В работе на сумму:          {:.2f} руб.".format(report["active_pipeline_value"]))
    print("Испытаний ОТК / возвратов:  {} / {} ({:.2f}%)".format(
        report["total_tests"], report["failed_tests"], report["defect_rate_pct"]
    ))
    if report["low_stock_components"]:
        print("Позиции, требующие пополнения:")
        for sku, name, stock, min_s in report["low_stock_components"]:
            print("  * {} ({}): остаток {}, минимум {}".format(sku, name, stock, min_s))
    else:
        print("Позиций ниже неснижаемого остатка нет.")


def run_app() -> None:
    menu_actions = {
        "1": handle_catalog_and_bom,
        "2": handle_production_queue,
        "3": handle_create_order,
        "4": handle_reserve_order,
        "5": handle_quality_inspection,
        "6": handle_warehouse,
        "7": handle_analytics,
    }

    while True:
        print("\n--------------------------------------------------------")
        print("  Учёт производства насосного оборудования")
        print("--------------------------------------------------------")
        print("  1. Каталог моделей и расчёт комплектации")
        print("  2. Очередь заказов в производстве")
        print("  3. Оформить новый заказ")
        print("  4. Запустить заказ в сборку")
        print("  5. Внести результаты испытаний ОТК")
        print("  6. Остатки комплектующих на складе")
        print("  7. Сводный отчёт по производству")
        print("  0. Выход")
        choice = input("Выбор: ").strip()

        if choice == "0":
            print("Работа завершена.")
            break
        action = menu_actions.get(choice)
        if action:
            try:
                action()
            except Exception as exc:
                print("\nОшибка:", exc)
        else:
            print("Неверный пункт меню (0-7).")


if __name__ == "__main__":
    run_app()