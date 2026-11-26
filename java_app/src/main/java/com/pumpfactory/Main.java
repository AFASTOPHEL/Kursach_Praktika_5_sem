package com.pumpfactory;

import com.pumpfactory.dao.PumpFactoryDao;
import com.pumpfactory.model.ComponentItem;
import com.pumpfactory.model.ProductionOrder;
import com.pumpfactory.model.Pump;
import com.pumpfactory.model.QualityTestResult;
import com.pumpfactory.service.ProductionService;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Scanner;

public class Main {
    private static final Scanner SCANNER = new Scanner(System.in);
    private static final ProductionService SERVICE = new ProductionService();
    private static final PumpFactoryDao DAO = new PumpFactoryDao(SERVICE);

    public static void main(String[] args) {
        while (true) {
            System.out.println("\n--------------------------------------------------------");
            System.out.println("  Учёт производства насосного оборудования");
            System.out.println("--------------------------------------------------------");
            System.out.println("  1. Каталог моделей и расчёт комплектации");
            System.out.println("  2. Очередь заказов в производстве");
            System.out.println("  3. Оформить новый заказ");
            System.out.println("  4. Запустить заказ в сборку");
            System.out.println("  5. Внести результаты испытаний ОТК");
            System.out.println("  6. Остатки комплектующих на складе");
            System.out.println("  7. Сводный отчёт по производству");
            System.out.println("  0. Выход");
            System.out.print("Выбор: ");

            String choice = SCANNER.nextLine().trim();
            if ("0".equals(choice)) {
                System.out.println("Работа завершена.");
                break;
            }
            try {
                switch (choice) {
                    case "1": handleCatalogAndBom(); break;
                    case "2": handleProductionQueue(); break;
                    case "3": handleCreateOrder(); break;
                    case "4": handleReserveOrder(); break;
                    case "5": handleQualityInspection(); break;
                    case "6": handleWarehouse(); break;
                    case "7": handleAnalytics(); break;
                    default:  System.out.println("Неверный пункт меню (0-7).");
                }
            } catch (Exception ex) {
                System.out.println("\nОшибка: " + ex.getMessage());
            }
        }
    }

    private static void handleCatalogAndBom() throws Exception {
        List<Pump> pumps = DAO.getAllPumps();
        System.out.println("\n--- Каталог насосного оборудования ---");
        System.out.printf("%-3s %-10s %-36s %-12s %7s %7s %7s%n",
                "ID", "Артикул", "Модель", "Тип", "Pгидр", "КПД", "Pвала");
        for (Pump p : pumps) {
            System.out.printf(Locale.US, "%-3d %-10s %-36s %-12s %6.2f  %5.0f%%  %6.2f%n",
                    p.getModelId(), p.getArticle(), cut(p.getModelName(), 36), p.getPumpType(),
                    p.calculateHydraulicPowerKw(), p.getTypicalEfficiency() * 100.0,
                    p.calculateEstimatedShaftPowerKw());
            System.out.println("    Контроль ОТК: " + p.getSpecialTestNote());
        }

        int modelId = readInt("\nID модели для расчёта комплектации (0 - назад): ");
        if (modelId == 0) return;

        List<ComponentItem> spec = DAO.getSpecification(modelId);
        if (spec.isEmpty()) {
            System.out.println("Спецификация для этой модели не задана.");
            return;
        }
        int qty = readInt("Количество единиц: ");
        ProductionService.BomReport bom = SERVICE.calculateBomAndDeficit(spec, qty);

        System.out.println("\nПотребность в комплектующих на " + qty + " шт.:");
        for (ComponentItem c : spec) {
            System.out.printf(Locale.US, "  - %-14s %-38s | нужно: %3d | склад: %3d | цена: %9.2f%n",
                    c.getSku(), cut(c.getComponentName(), 38),
                    c.getQtyRequired() * qty, c.getStockQty(), c.getUnitPrice());
        }
        System.out.printf(Locale.US, "Стоимость комплектующих на 1 шт.: %.2f руб.%n", bom.getMaterialsCostPerUnit());
        if (bom.canProduce()) {
            System.out.println("Наличие на складе: достаточно для запуска.");
        } else {
            System.out.println("Наличие на складе: не хватает позиций:");
            for (String desc : bom.getDeficitDescriptions()) {
                System.out.println("  * " + desc);
            }
        }
    }

    private static void handleProductionQueue() throws Exception {
        List<ProductionOrder> queue = SERVICE.buildProductionQueue(DAO.getAllOrders());
        System.out.println("\n--- Очередь производственных заказов ---");
        if (queue.isEmpty()) {
            System.out.println("Активных заказов нет.");
            return;
        }
        System.out.printf("%-4s %-4s %-12s %-14s %-26s %4s %12s %-20s%n",
                "ID", "Пр.", "Срок", "Статус", "Модель", "Шт.", "Сумма, руб.", "Мастер");
        for (ProductionOrder o : queue) {
            System.out.printf(Locale.US, "%-4d %-4d %-12s %-14s %-26s %4d %12.2f %-20s%n",
                    o.getOrderId(), o.getPriority(), o.getDeadlineDate(), o.getStatus(),
                    cut(o.getModelName(), 26), o.getQuantity(), o.getTotalCost(), cut(o.getAssemblerName(), 20));
        }
    }

    private static void handleCreateOrder() throws Exception {
        System.out.println("\n--- Новый производственный заказ ---");
        printMap("Заказчики:", DAO.getClientsMap());
        int clientId = readInt("ID заказчика: ");

        System.out.println("\nМодели:");
        for (Pump p : DAO.getAllPumps()) {
            System.out.printf("  [%d] %s (%s)%n", p.getModelId(), p.getModelName(), p.getArticle());
        }
        int modelId = readInt("ID модели: ");

        printMap("\nМенеджеры:", DAO.getEmployeesByRole("MANAGER"));
        int managerId = readInt("ID менеджера: ");

        int qty = readInt("Количество: ");
        int priority = readInt("Приоритет (1 - высокий, 2 - средний, 3 - низкий): ");
        System.out.print("Срок сдачи (ГГГГ-ММ-ДД): ");
        LocalDate deadline = LocalDate.parse(SCANNER.nextLine().trim());

        int orderId = DAO.createOrder(clientId, modelId, managerId, qty, priority, deadline);
        System.out.println("Заказ #" + orderId + " создан (статус NEW).");
    }

    private static void handleReserveOrder() throws Exception {
        System.out.println("\n--- Запуск заказа в сборку ---");
        boolean found = false;
        for (ProductionOrder o : DAO.getAllOrders()) {
            if ("NEW".equals(o.getStatus())) {
                System.out.printf("  [#%d] %s — %s (%d шт., срок %s)%n",
                        o.getOrderId(), o.getCompanyName(), o.getModelName(), o.getQuantity(), o.getDeadlineDate());
                found = true;
            }
        }
        if (!found) {
            System.out.println("Нет новых заказов для запуска.");
            return;
        }

        int orderId = readInt("ID заказа: ");
        printMap("\nМастера сборки:", DAO.getEmployeesByRole("ASSEMBLER"));
        int assemblerId = readInt("ID мастера: ");

        PumpFactoryDao.ReservationResult res = DAO.reserveAndStartOrder(orderId, assemblerId);
        if (res.isSuccess()) {
            System.out.printf(Locale.US, "Комплектующие списаны, заказ #%d передан в цех. Итоговая сумма: %.2f руб.%n",
                    orderId, res.getUpdatedCost());
        } else {
            System.out.println("Запуск невозможен — дефицит на складе:");
            for (String desc : res.getBomReport().getDeficitDescriptions()) {
                System.out.println("  * " + desc);
            }
        }
    }

    private static void handleQualityInspection() throws Exception {
        System.out.println("\n--- Регистрация испытаний ОТК ---");
        boolean found = false;
        for (ProductionOrder o : DAO.getAllOrders()) {
            String st = o.getStatus();
            if ("IN_PRODUCTION".equals(st) || "TESTING".equals(st) || "REWORK".equals(st)) {
                System.out.printf("  [#%d] %s | %s | %s%n",
                        o.getOrderId(), o.getCompanyName(), st, o.getModelName());
                found = true;
            }
        }
        if (!found) {
            System.out.println("Нет заказов для проверки.");
            return;
        }

        int orderId = readInt("ID заказа: ");
        printMap("\nИнженеры ОТК:", DAO.getEmployeesByRole("QA_ENGINEER"));
        int inspectorId = readInt("ID инженера ОТК: ");

        double head = readDouble("Фактический напор (м): ");
        double flow = readDouble("Фактическая подача (м3/ч): ");
        boolean hermetic = readYesNo("Герметичность в норме? (y/n): ");
        System.out.print("Комментарий (Enter — пропустить): ");
        String notes = SCANNER.nextLine();

        QualityTestResult res = DAO.runQualityInspection(orderId, inspectorId, head, flow, hermetic, notes);
        System.out.printf(Locale.US, "\nПротокол #%d: %s%n",
                res.getTestId(), res.isPassed() ? "ГОДЕН (COMPLETED)" : "НА ДОРАБОТКУ (REWORK)");
        System.out.printf(Locale.US, "Отклонение напора: %.2f%% | подачи: %.2f%%%n",
                res.getHeadDeviationPct(), res.getFlowDeviationPct());
        System.out.println("Заключение: " + res.getNotes());
    }

    private static void handleWarehouse() throws Exception {
        System.out.println("\n--- Склад комплектующих ---");
        System.out.printf("%-14s %-40s %6s %6s %10s %-10s%n",
                "Артикул", "Наименование", "Склад", "Мин.", "Цена", "Статус");
        for (ComponentItem c : DAO.getAllComponents()) {
            System.out.printf(Locale.US, "%-14s %-40s %6d %6d %10.2f %-10s%n",
                    c.getSku(), cut(c.getComponentName(), 40),
                    c.getStockQty(), c.getMinStockQty(), c.getUnitPrice(),
                    c.isLowStock() ? "Дозаказ" : "В норме");
        }
    }

    private static void handleAnalytics() throws Exception {
        ProductionService.AnalyticsReport r = SERVICE.computeAnalytics(
                DAO.getAllOrders(), DAO.getAllQualityTests(), DAO.getAllComponents()
        );
        System.out.println("\n--- Сводный отчёт по производству ---");
        System.out.println("Всего заказов:              " + r.getTotalOrders());
        System.out.println("По статусам:                " + r.getStatusCounts());
        System.out.printf(Locale.US, "Выполнено на сумму:         %.2f руб.%n", r.getCompletedRevenue());
        System.out.printf(Locale.US, "В работе на сумму:          %.2f руб.%n", r.getActivePipelineValue());
        System.out.printf(Locale.US, "Испытаний ОТК / возвратов:  %d / %d (%.2f%%)%n",
                r.getTotalTests(), r.getFailedTests(), r.getDefectRatePct());
        if (r.getLowStockComponents().isEmpty()) {
            System.out.println("Позиций ниже неснижаемого остатка нет.");
        } else {
            System.out.println("Позиции, требующие пополнения:");
            for (ComponentItem c : r.getLowStockComponents()) {
                System.out.printf("  * %s (%s): остаток %d, минимум %d%n",
                        c.getSku(), c.getComponentName(), c.getStockQty(), c.getMinStockQty());
            }
        }
    }

    private static void printMap(String title, Map<Integer, String> map) {
        System.out.println(title);
        for (Map.Entry<Integer, String> e : map.entrySet()) {
            System.out.printf("  [%d] %s%n", e.getKey(), e.getValue());
        }
    }

    private static int readInt(String prompt) {
        while (true) {
            System.out.print(prompt);
            try {
                return Integer.parseInt(SCANNER.nextLine().trim());
            } catch (NumberFormatException e) {
                System.out.println("Введите целое число.");
            }
        }
    }

    private static double readDouble(String prompt) {
        while (true) {
            System.out.print(prompt);
            try {
                return Double.parseDouble(SCANNER.nextLine().trim().replace(',', '.'));
            } catch (NumberFormatException e) {
                System.out.println("Введите число.");
            }
        }
    }

    private static boolean readYesNo(String prompt) {
        while (true) {
            System.out.print(prompt);
            String s = SCANNER.nextLine().trim().toLowerCase();
            if ("y".equals(s) || "yes".equals(s) || "д".equals(s) || "да".equals(s) || "1".equals(s)) return true;
            if ("n".equals(s) || "no".equals(s) || "н".equals(s) || "нет".equals(s) || "0".equals(s)) return false;
            System.out.println("Введите y или n.");
        }
    }

    private static String cut(String s, int maxLen) {
        return s.length() <= maxLen ? s : s.substring(0, maxLen);
    }
}