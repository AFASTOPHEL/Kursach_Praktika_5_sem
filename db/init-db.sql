DROP TABLE IF EXISTS quality_tests CASCADE;
DROP TABLE IF EXISTS production_orders CASCADE;
DROP TABLE IF EXISTS pump_specifications CASCADE;
DROP TABLE IF EXISTS components CASCADE;
DROP TABLE IF EXISTS pump_models CASCADE;
DROP TABLE IF EXISTS employees CASCADE;
DROP TABLE IF EXISTS clients CASCADE;

CREATE TABLE clients (
    client_id      SERIAL PRIMARY KEY,
    company_name   VARCHAR(150) NOT NULL,
    inn            VARCHAR(12)  NOT NULL UNIQUE,
    contact_person VARCHAR(120) NOT NULL,
    phone          VARCHAR(30),
    email          VARCHAR(100)
);

CREATE TABLE employees (
    employee_id SERIAL PRIMARY KEY,
    full_name   VARCHAR(120) NOT NULL,
    role        VARCHAR(40)  NOT NULL CHECK (role IN ('MANAGER', 'ASSEMBLER', 'QA_ENGINEER')),
    department  VARCHAR(80)  NOT NULL,
    hourly_rate NUMERIC(10, 2) NOT NULL CHECK (hourly_rate > 0)
);

CREATE TABLE pump_models (
    model_id         SERIAL PRIMARY KEY,
    article          VARCHAR(40)  NOT NULL UNIQUE,
    model_name       VARCHAR(150) NOT NULL,
    pump_type        VARCHAR(30)  NOT NULL CHECK (pump_type IN ('CENTRIFUGAL', 'SUBMERSIBLE', 'SCREW')),
    nominal_head_m   NUMERIC(8, 2) NOT NULL CHECK (nominal_head_m > 0),
    nominal_flow_m3h NUMERIC(8, 2) NOT NULL CHECK (nominal_flow_m3h > 0),
    power_kw         NUMERIC(8, 2) NOT NULL CHECK (power_kw > 0),
    assembly_hours   NUMERIC(6, 2) NOT NULL CHECK (assembly_hours > 0),
    base_price       NUMERIC(12, 2) NOT NULL CHECK (base_price > 0),
    tolerance_pct    NUMERIC(4, 2) NOT NULL DEFAULT 5.00 CHECK (tolerance_pct > 0 AND tolerance_pct <= 20)
);

CREATE TABLE components (
    component_id   SERIAL PRIMARY KEY,
    sku            VARCHAR(40)  NOT NULL UNIQUE,
    component_name VARCHAR(150) NOT NULL,
    category       VARCHAR(50)  NOT NULL,
    stock_qty      INTEGER      NOT NULL DEFAULT 0 CHECK (stock_qty >= 0),
    min_stock_qty  INTEGER      NOT NULL DEFAULT 5 CHECK (min_stock_qty >= 0),
    unit_price     NUMERIC(12, 2) NOT NULL CHECK (unit_price >= 0)
);

CREATE TABLE pump_specifications (
    model_id     INTEGER NOT NULL REFERENCES pump_models(model_id) ON DELETE CASCADE,
    component_id INTEGER NOT NULL REFERENCES components(component_id) ON DELETE RESTRICT,
    qty_required INTEGER NOT NULL CHECK (qty_required > 0),
    PRIMARY KEY (model_id, component_id)
);

CREATE TABLE production_orders (
    order_id      SERIAL PRIMARY KEY,
    client_id     INTEGER NOT NULL REFERENCES clients(client_id) ON DELETE RESTRICT,
    model_id      INTEGER NOT NULL REFERENCES pump_models(model_id) ON DELETE RESTRICT,
    manager_id    INTEGER NOT NULL REFERENCES employees(employee_id) ON DELETE RESTRICT,
    assembler_id  INTEGER REFERENCES employees(employee_id) ON DELETE RESTRICT,
    quantity      INTEGER NOT NULL CHECK (quantity > 0),
    priority      INTEGER NOT NULL DEFAULT 2 CHECK (priority BETWEEN 1 AND 3),
    order_date    DATE    NOT NULL DEFAULT CURRENT_DATE,
    deadline_date DATE    NOT NULL,
    status        VARCHAR(20) NOT NULL DEFAULT 'NEW'
                  CHECK (status IN ('NEW', 'RESERVED', 'IN_PRODUCTION', 'TESTING', 'REWORK', 'COMPLETED', 'CANCELLED')),
    total_cost    NUMERIC(14, 2) NOT NULL DEFAULT 0 CHECK (total_cost >= 0),
    CONSTRAINT chk_order_dates CHECK (deadline_date >= order_date)
);

CREATE TABLE quality_tests (
    test_id           SERIAL PRIMARY KEY,
    order_id          INTEGER NOT NULL REFERENCES production_orders(order_id) ON DELETE CASCADE,
    inspector_id      INTEGER NOT NULL REFERENCES employees(employee_id) ON DELETE RESTRICT,
    test_date         TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    measured_head_m   NUMERIC(8, 2) NOT NULL CHECK (measured_head_m >= 0),
    measured_flow_m3h NUMERIC(8, 2) NOT NULL CHECK (measured_flow_m3h >= 0),
    is_hermetic       BOOLEAN NOT NULL,
    passed            BOOLEAN NOT NULL,
    notes             TEXT
);

CREATE INDEX idx_orders_status ON production_orders(status);
CREATE INDEX idx_orders_deadline ON production_orders(deadline_date);
CREATE INDEX idx_tests_order ON quality_tests(order_id);

INSERT INTO clients (company_name, inn, contact_person, phone, email) VALUES
('ООО "ВодоканалСтрой"', '7701234567', 'Смирнов Алексей Петрович', '+7-495-111-22-33', 'smirnov@vodokanalstroy.ru'),
('АО "НефтеХимСервис"', '1655987654', 'Кузнецова Марина Игоревна', '+7-843-222-33-44', 'zakupki@neftehim.ru'),
('МУП "Теплоэнерго"', '5260456789', 'Волков Дмитрий Сергеевич', '+7-831-333-44-55', 'volkov@teploenergo.ru'),
('ООО "АгроМелиорация"', '2310765432', 'Орлов Иван Николаевич', '+7-861-444-55-66', 'orlov@agromel.ru');

INSERT INTO employees (full_name, role, department, hourly_rate) VALUES
('Петров Сергей Александрович', 'MANAGER', 'Отдел продаж и планирования', 950.00),
('Соколов Андрей Викторович', 'ASSEMBLER', 'Сборочный цех №1', 850.00),
('Морозов Павел Дмитриевич', 'ASSEMBLER', 'Сборочный цех №2', 900.00),
('Егорова Елена Владимировна', 'QA_ENGINEER', 'Отдел технического контроля (ОТК)', 1100.00),
('Титов Максим Олегович', 'QA_ENGINEER', 'Отдел технического контроля (ОТК)', 1050.00);

INSERT INTO pump_models (article, model_name, pump_type, nominal_head_m, nominal_flow_m3h, power_kw, assembly_hours, base_price, tolerance_pct) VALUES
('PMP-K80',  'Насос консольный К 80-65-160',          'CENTRIFUGAL', 32.00,  50.00,  7.50,  12.0, 25000.00, 5.00),
('PMP-ECV6', 'Насос скважинный погружной ЭЦВ 6-10-80','SUBMERSIBLE', 80.00,  10.00,  4.00,  10.0, 22000.00, 4.00),
('PMP-1V20', 'Насос одновинтовой 1В 20/5',            'SCREW',       50.00,  20.00,  5.50,  16.0, 35000.00, 6.00),
('PMP-D320', 'Насос двустороннего входа Д 320-50',    'CENTRIFUGAL', 50.00, 320.00, 75.00,  28.0, 65000.00, 5.00);

INSERT INTO components (sku, component_name, category, stock_qty, min_stock_qty, unit_price) VALUES
('CMP-BODY-CI',  'Корпус чугунный СЧ20 (фланцевый)',       'Корпусные детали',    18,  6, 14500.00),
('CMP-BODY-SS',  'Корпус нержавеющий AISI 304 (погружной)','Корпусные детали',    12,  5, 19000.00),
('CMP-IMP-160',  'Рабочее колесо Ø160 мм',                 'Проточная часть',     25,  8,  6200.00),
('CMP-IMP-320',  'Рабочее колесо двустороннего входа',     'Проточная часть',      4,  4, 24000.00),
('CMP-SCREW-PR', 'Винтовая пара (ротор + статор)',         'Проточная часть',      9,  4, 28500.00),
('CMP-SHAFT-40X','Вал приводной (сталь 40Х)',              'Механика',            30, 10,  4800.00),
('CMP-SEAL-28',  'Торцевое уплотнение SiC/SiC',            'Уплотнения',          45, 15,  3100.00),
('CMP-BEAR-6308','Подшипниковый узел 6308-2RS',            'Механика',            60, 20,  1400.00),
('CMP-MTR-7.5',  'Электродвигатель АИР 132S2 (7.5 кВт)',   'Приводы',             15,  5, 31000.00),
('CMP-MTR-4.0P', 'Электродвигатель погружной ПЭДВ 4 кВт',  'Приводы',             11,  5, 27500.00),
('CMP-MTR-5.5',  'Мотор-редуктор 5.5 кВт',                 'Приводы',              6,  4, 38000.00),
('CMP-MTR-75',   'Электродвигатель АИР 250M4 (75 кВт)',    'Приводы',              3,  3, 145000.00),
('CMP-VALVE-CHK','Обратный клапан встроенный',             'Арматура',            20,  8,  2900.00);

INSERT INTO pump_specifications (model_id, component_id, qty_required) VALUES
(1, 1, 1), (1, 3, 1), (1, 6, 1), (1, 7, 1), (1, 8, 2), (1, 9, 1),
(2, 2, 1), (2, 3, 4), (2, 6, 1), (2, 7, 1), (2, 10, 1), (2, 13, 1),
(3, 1, 1), (3, 5, 1), (3, 6, 1), (3, 7, 2), (3, 8, 2), (3, 11, 1),
(4, 1, 1), (4, 4, 1), (4, 6, 1), (4, 7, 2), (4, 8, 2), (4, 12, 1);

INSERT INTO production_orders (client_id, model_id, manager_id, assembler_id, quantity, priority, order_date, deadline_date, status, total_cost) VALUES
(1, 1, 1, 2,    4, 1, CURRENT_DATE - 10, CURRENT_DATE + 5,  'TESTING',       0),
(2, 3, 1, 3,    2, 1, CURRENT_DATE - 7,  CURRENT_DATE + 3,  'IN_PRODUCTION', 0),
(3, 4, 1, NULL, 5, 2, CURRENT_DATE - 2,  CURRENT_DATE + 20, 'NEW',           0),
(4, 2, 1, 2,    3, 2, CURRENT_DATE - 14, CURRENT_DATE - 1,  'COMPLETED',     0),
(1, 1, 1, 2,    2, 3, CURRENT_DATE - 5,  CURRENT_DATE + 12, 'REWORK',        0);

UPDATE production_orders po
SET total_cost = po.quantity * (
    pm.base_price
    + pm.assembly_hours * COALESCE(
        (SELECT e.hourly_rate FROM employees e WHERE e.employee_id = po.assembler_id),
        850.00
    )
    + (
        SELECT SUM(ps.qty_required * c.unit_price)
        FROM pump_specifications ps
        JOIN components c ON c.component_id = ps.component_id
        WHERE ps.model_id = po.model_id
    )
)
FROM pump_models pm
WHERE po.model_id = pm.model_id;

INSERT INTO quality_tests (order_id, inspector_id, test_date, measured_head_m, measured_flow_m3h, is_hermetic, passed, notes) VALUES
(4, 4, CURRENT_TIMESTAMP - INTERVAL '2 days', 81.20, 10.10, TRUE,  TRUE,  'Параметры в пределах допуска ГОСТ 6134-2007'),
(5, 5, CURRENT_TIMESTAMP - INTERVAL '1 day',  28.40, 44.50, FALSE, FALSE, 'Течь по торцевому уплотнению, занижен напор. Возврат в цех.'),
(1, 4, CURRENT_TIMESTAMP - INTERVAL '4 hours',31.80, 49.60, TRUE,  TRUE,  'Испытания пройдены успешно, готов к отгрузке');