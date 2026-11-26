package com.pumpfactory.dao;

import com.pumpfactory.model.ComponentItem;
import com.pumpfactory.model.ProductionOrder;
import com.pumpfactory.model.Pump;
import com.pumpfactory.model.PumpFactory;
import com.pumpfactory.model.QualityTestResult;
import com.pumpfactory.service.ProductionService;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class PumpFactoryDao {
    private final ProductionService service;

    public PumpFactoryDao(ProductionService service) {
        this.service = service;
    }

    public static class ReservationResult {
        private final boolean success;
        private final ProductionService.BomReport bomReport;
        private final double updatedCost;

        public ReservationResult(boolean success, ProductionService.BomReport bomReport, double updatedCost) {
            this.success = success;
            this.bomReport = bomReport;
            this.updatedCost = updatedCost;
        }

        public boolean isSuccess() { return success; }
        public ProductionService.BomReport getBomReport() { return bomReport; }
        public double getUpdatedCost() { return updatedCost; }
    }

    public List<Pump> getAllPumps() throws SQLException {
        String sql = "SELECT * FROM pump_models ORDER BY model_id";
        List<Pump> list = new ArrayList<Pump>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapPump(rs));
            }
        }
        return list;
    }

    public Pump getPumpById(int modelId) throws SQLException {
        String sql = "SELECT * FROM pump_models WHERE model_id = ?";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, modelId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapPump(rs) : null;
            }
        }
    }

    public List<ComponentItem> getSpecification(int modelId) throws SQLException {
        String sql = "SELECT c.component_id, c.sku, c.component_name, c.category, "
                + "c.stock_qty, c.min_stock_qty, c.unit_price, ps.qty_required "
                + "FROM pump_specifications ps "
                + "JOIN components c ON c.component_id = ps.component_id "
                + "WHERE ps.model_id = ? ORDER BY c.component_id";
        List<ComponentItem> list = new ArrayList<ComponentItem>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, modelId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new ComponentItem(
                            rs.getInt("component_id"),
                            rs.getString("sku"),
                            rs.getString("component_name"),
                            rs.getString("category"),
                            rs.getInt("stock_qty"),
                            rs.getInt("min_stock_qty"),
                            rs.getDouble("unit_price"),
                            rs.getInt("qty_required")
                    ));
                }
            }
        }
        return list;
    }

    public List<ComponentItem> getAllComponents() throws SQLException {
        String sql = "SELECT * FROM components ORDER BY component_id";
        List<ComponentItem> list = new ArrayList<ComponentItem>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new ComponentItem(
                        rs.getInt("component_id"),
                        rs.getString("sku"),
                        rs.getString("component_name"),
                        rs.getString("category"),
                        rs.getInt("stock_qty"),
                        rs.getInt("min_stock_qty"),
                        rs.getDouble("unit_price"),
                        0
                ));
            }
        }
        return list;
    }

    public Map<Integer, String> getClientsMap() throws SQLException {
        String sql = "SELECT client_id, company_name, inn FROM clients ORDER BY client_id";
        Map<Integer, String> map = new LinkedHashMap<Integer, String>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                map.put(rs.getInt("client_id"),
                        rs.getString("company_name") + " (ИНН: " + rs.getString("inn") + ")");
            }
        }
        return map;
    }

    public Map<Integer, String> getEmployeesByRole(String role) throws SQLException {
        String sql = "SELECT employee_id, full_name, hourly_rate FROM employees WHERE role = ? ORDER BY employee_id";
        Map<Integer, String> map = new LinkedHashMap<Integer, String>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, role);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    map.put(rs.getInt("employee_id"),
                            String.format("%s (%.0f руб/ч)", rs.getString("full_name"), rs.getDouble("hourly_rate")));
                }
            }
        }
        return map;
    }

    public List<ProductionOrder> getAllOrders() throws SQLException {
        String sql = "SELECT po.order_id, c.company_name, po.model_id, pm.model_name, "
                + "po.quantity, po.priority, po.order_date, po.deadline_date, "
                + "po.status, po.total_cost, COALESCE(asm.full_name, 'Не назначен') AS assembler_name "
                + "FROM production_orders po "
                + "JOIN clients c ON c.client_id = po.client_id "
                + "JOIN pump_models pm ON pm.model_id = po.model_id "
                + "LEFT JOIN employees asm ON asm.employee_id = po.assembler_id "
                + "ORDER BY po.order_id";
        List<ProductionOrder> list = new ArrayList<ProductionOrder>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new ProductionOrder(
                        rs.getInt("order_id"),
                        rs.getString("company_name"),
                        rs.getInt("model_id"),
                        rs.getString("model_name"),
                        rs.getInt("quantity"),
                        rs.getInt("priority"),
                        rs.getDate("order_date").toLocalDate(),
                        rs.getDate("deadline_date").toLocalDate(),
                        rs.getString("status"),
                        rs.getDouble("total_cost"),
                        rs.getString("assembler_name")
                ));
            }
        }
        return list;
    }

    public List<QualityTestResult> getAllQualityTests() throws SQLException {
        String sql = "SELECT test_id, order_id, measured_head_m, measured_flow_m3h, "
                + "is_hermetic, passed, notes FROM quality_tests ORDER BY test_date DESC";
        List<QualityTestResult> list = new ArrayList<QualityTestResult>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new QualityTestResult(
                        rs.getInt("test_id"),
                        rs.getInt("order_id"),
                        rs.getDouble("measured_head_m"),
                        rs.getDouble("measured_flow_m3h"),
                        rs.getBoolean("is_hermetic"),
                        rs.getBoolean("passed"),
                        rs.getBoolean("passed") ? "COMPLETED" : "REWORK",
                        0.0, 0.0,
                        rs.getString("notes")
                ));
            }
        }
        return list;
    }

    public int createOrder(int clientId, int modelId, int managerId,
                           int quantity, int priority, LocalDate deadlineDate) throws SQLException {
        LocalDate today = LocalDate.now();
        if (deadlineDate.isBefore(today)) {
            throw new IllegalArgumentException("Дедлайн не может быть раньше сегодняшнего дня.");
        }
        Pump pump = getPumpById(modelId);
        if (pump == null) {
            throw new IllegalArgumentException("Модель насоса не найдена.");
        }

        List<ComponentItem> spec = getSpecification(modelId);
        ProductionService.BomReport bom = service.calculateBomAndDeficit(spec, quantity);
        double totalCost = service.calculateOrderCost(
                pump, quantity, DatabaseConfig.DEFAULT_ASSEMBLER_RATE, bom.getMaterialsCostPerUnit()
        );

        String sql = "INSERT INTO production_orders "
                + "(client_id, model_id, manager_id, quantity, priority, order_date, deadline_date, status, total_cost) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, 'NEW', ?) RETURNING order_id";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, clientId);
            ps.setInt(2, modelId);
            ps.setInt(3, managerId);
            ps.setInt(4, quantity);
            ps.setInt(5, priority);
            ps.setDate(6, Date.valueOf(today));
            ps.setDate(7, Date.valueOf(deadlineDate));
            ps.setDouble(8, totalCost);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    public ReservationResult reserveAndStartOrder(int orderId, int assemblerId) throws SQLException {
        Connection conn = DatabaseConfig.getConnection();
        try {
            conn.setAutoCommit(false);

            int modelId;
            int quantity;
            String status;
            Pump pump;

            String orderSql = "SELECT po.model_id, po.quantity, po.status, pm.* "
                    + "FROM production_orders po "
                    + "JOIN pump_models pm ON pm.model_id = po.model_id "
                    + "WHERE po.order_id = ? FOR UPDATE";
            try (PreparedStatement ps = conn.prepareStatement(orderSql)) {
                ps.setInt(1, orderId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("Заказ #" + orderId + " не найден.");
                    }
                    status = rs.getString("status");
                    if (!"NEW".equals(status)) {
                        throw new IllegalStateException("Запустить можно только заказ в статусе NEW (сейчас: " + status + ").");
                    }
                    modelId = rs.getInt("model_id");
                    quantity = rs.getInt("quantity");
                    pump = mapPump(rs);
                }
            }

            double assemblerRate;
            String empSql = "SELECT hourly_rate FROM employees WHERE employee_id = ? AND role = 'ASSEMBLER'";
            try (PreparedStatement ps = conn.prepareStatement(empSql)) {
                ps.setInt(1, assemblerId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("Сотрудник #" + assemblerId + " не является мастером сборки.");
                    }
                    assemblerRate = rs.getDouble("hourly_rate");
                }
            }

            List<ComponentItem> spec = new ArrayList<ComponentItem>();
            String specSql = "SELECT c.component_id, c.sku, c.component_name, c.category, "
                    + "c.stock_qty, c.min_stock_qty, c.unit_price, ps.qty_required "
                    + "FROM pump_specifications ps "
                    + "JOIN components c ON c.component_id = ps.component_id "
                    + "WHERE ps.model_id = ? FOR UPDATE";
            try (PreparedStatement ps = conn.prepareStatement(specSql)) {
                ps.setInt(1, modelId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        spec.add(new ComponentItem(
                                rs.getInt("component_id"),
                                rs.getString("sku"),
                                rs.getString("component_name"),
                                rs.getString("category"),
                                rs.getInt("stock_qty"),
                                rs.getInt("min_stock_qty"),
                                rs.getDouble("unit_price"),
                                rs.getInt("qty_required")
                        ));
                    }
                }
            }

            ProductionService.BomReport bom = service.calculateBomAndDeficit(spec, quantity);
            if (!bom.canProduce()) {
                conn.rollback();
                return new ReservationResult(false, bom, 0.0);
            }

            String deductSql = "UPDATE components SET stock_qty = stock_qty - ? WHERE component_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(deductSql)) {
                for (ComponentItem item : spec) {
                    ps.setInt(1, item.getQtyRequired() * quantity);
                    ps.setInt(2, item.getComponentId());
                    ps.executeUpdate();
                }
            }

            double updatedCost = service.calculateOrderCost(pump, quantity, assemblerRate, bom.getMaterialsCostPerUnit());
            String updateOrderSql = "UPDATE production_orders "
                    + "SET status = 'IN_PRODUCTION', assembler_id = ?, total_cost = ? WHERE order_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(updateOrderSql)) {
                ps.setInt(1, assemblerId);
                ps.setDouble(2, updatedCost);
                ps.setInt(3, orderId);
                ps.executeUpdate();
            }

            conn.commit();
            return new ReservationResult(true, bom, updatedCost);
        } catch (Exception ex) {
            conn.rollback();
            if (ex instanceof SQLException) throw (SQLException) ex;
            if (ex instanceof RuntimeException) throw (RuntimeException) ex;
            throw new RuntimeException(ex);
        } finally {
            conn.setAutoCommit(true);
            conn.close();
        }
    }

    public QualityTestResult runQualityInspection(int orderId, int inspectorId,
                                                  double measuredHead, double measuredFlow,
                                                  boolean isHermetic, String extraNotes) throws SQLException {
        Connection conn = DatabaseConfig.getConnection();
        try {
            conn.setAutoCommit(false);

            Pump pump;
            String sql = "SELECT pm.* FROM production_orders po "
                    + "JOIN pump_models pm ON pm.model_id = po.model_id "
                    + "WHERE po.order_id = ? FOR UPDATE";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, orderId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("Заказ #" + orderId + " не найден.");
                    }
                    pump = mapPump(rs);
                }
            }

            QualityTestResult eval = service.evaluateQualityTest(pump, orderId, measuredHead, measuredFlow, isHermetic);
            String fullNotes = eval.getNotes();
            if (extraNotes != null && !extraNotes.trim().isEmpty()) {
                fullNotes = fullNotes + " Примечание: " + extraNotes.trim();
            }

            int testId;
            String insertSql = "INSERT INTO quality_tests "
                    + "(order_id, inspector_id, measured_head_m, measured_flow_m3h, is_hermetic, passed, notes) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING test_id";
            try (PreparedStatement ps = conn.prepareStatement(insertSql)) {
                ps.setInt(1, orderId);
                ps.setInt(2, inspectorId);
                ps.setDouble(3, measuredHead);
                ps.setDouble(4, measuredFlow);
                ps.setBoolean(5, isHermetic);
                ps.setBoolean(6, eval.isPassed());
                ps.setString(7, fullNotes);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    testId = rs.getInt(1);
                }
            }

            String updSql = "UPDATE production_orders SET status = ? WHERE order_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(updSql)) {
                ps.setString(1, eval.getNextStatus());
                ps.setInt(2, orderId);
                ps.executeUpdate();
            }

            conn.commit();
            return new QualityTestResult(
                    testId, orderId, measuredHead, measuredFlow, isHermetic,
                    eval.isPassed(), eval.getNextStatus(),
                    eval.getHeadDeviationPct(), eval.getFlowDeviationPct(), fullNotes
            );
        } catch (Exception ex) {
            conn.rollback();
            if (ex instanceof SQLException) throw (SQLException) ex;
            if (ex instanceof RuntimeException) throw (RuntimeException) ex;
            throw new RuntimeException(ex);
        } finally {
            conn.setAutoCommit(true);
            conn.close();
        }
    }

    private Pump mapPump(ResultSet rs) throws SQLException {
        return PumpFactory.createPump(
                rs.getInt("model_id"),
                rs.getString("article"),
                rs.getString("model_name"),
                rs.getString("pump_type"),
                rs.getDouble("nominal_head_m"),
                rs.getDouble("nominal_flow_m3h"),
                rs.getDouble("power_kw"),
                rs.getDouble("assembly_hours"),
                rs.getDouble("base_price"),
                rs.getDouble("tolerance_pct")
        );
    }
}