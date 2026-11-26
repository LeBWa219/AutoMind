-- ============================================================================
-- V9: Полная связка «водитель ↔ автомобиль» и расширение парка (запрос
-- заказчика). Требования:
--   1. Больше машин «в рейсе» — заметнее работа парка на мониторинге.
--   2. Строгая связка 1:1: не должно остаться ни водителя без автомобиля,
--      ни автомобиля без водителя.
--
-- Что было после V7+V8: 10 машин и 15 водителей; активные закрепления
-- отсутствовали у водителей 6, 10, 11, 13, 14, 15, а автомобиль 6 (Largus,
-- неактивный) не имел действующего водителя. Статусы были рассинхронизированы:
-- машины 3 и 7 двигались по телеметрии, но числились ACTIVE; машина 2 имела
-- маршрут PLANNED при свободном водителе; водитель 1 был AVAILABLE, хотя его
-- ГАЗель — в рейсе.
--
-- Итог после V9: 15 машин ↔ 15 водителей, у каждого ровно один активный
-- закреплённый напарник; 7 машин «в рейсе» с согласованными статусами
-- водителей, маршрутами и телеметрией.
-- ============================================================================

-- 1. Возвращаем закрепление «водитель 6 — Largus (машина 6)»: оно было
--    закрыто исторически, из-за чего у парка остались «сироты» с двух сторон.
UPDATE driver_vehicle_assignments
SET is_active = TRUE, unassigned_at = NULL
WHERE driver_id = 6 AND vehicle_id = 6;

UPDATE vehicles SET status = 'ACTIVE' WHERE id = 6;

-- 2. Синхронизация статусов машин и водителей (машина в рейсе ⇔ водитель в рейсе)
UPDATE vehicles SET status = 'ON_TRIP' WHERE id IN (2, 3, 7);
UPDATE drivers SET status = 'ON_TRIP'  WHERE id IN (1, 2, 7);

-- 3. Новые автомобили (id 11–15): по одному на каждого водителя без машины
INSERT INTO vehicles (id, registration_number, vin, brand, model, production_year, fuel_type,
                      fuel_consumption_rate, load_capacity, mileage, status) VALUES
    (11, 'Р 210 КР 77', 'X96ZH450H4C5DL713', 'ГАЗ',    'ГАЗель NEXT',  2022, 'DIESEL', 17.50, 3500.00,  31240.0,  'ON_TRIP'),
    (12, 'С 330 СС 50', 'KMJHD78BXMC049512', 'Hyundai', 'HD78 Modern',  2021, 'DIESEL', 18.50, 4600.00,  74120.0,  'MAINTENANCE'),
    (13, 'Х 540 ХХ 77', 'WF0DXXTTB8KP51234', 'Ford',   'Transit',      2020, 'DIESEL', 14.00, 1600.00,  99870.0,  'ACTIVE'),
    (14, 'К 651 КМ 50', 'JALN4W47KM7001234', 'Isuzu',  'NQR',          2019, 'DIESEL', 20.50, 8500.00,  143560.0, 'ACTIVE'),
    (15, 'М 842 МВ 77', 'ZCFC51B0XJ6K54321', 'Iveco',  'EuroCargo',    2021, 'DIESEL', 24.00, 7000.00,  68230.0,  'ON_TRIP');
SELECT setval('vehicles_id_seq', (SELECT MAX(id) FROM vehicles));

-- 4. Закрепления новых машин: 11→10 (Зайцев), 12→11 (Белов), 13→13 (Орлов),
--    14→14 (Ким), 15→15 (Данилов). Теперь у всех 15 водителей есть машина.
INSERT INTO driver_vehicle_assignments (driver_id, vehicle_id, assigned_at, unassigned_at, is_active) VALUES
    (10, 11, TIMESTAMP WITH TIME ZONE '2026-03-15 09:00:00', NULL, TRUE),
    (11, 12, TIMESTAMP WITH TIME ZONE '2026-02-20 09:00:00', NULL, TRUE),
    (13, 13, TIMESTAMP WITH TIME ZONE '2026-03-01 09:00:00', NULL, TRUE),
    (14, 14, TIMESTAMP WITH TIME ZONE '2026-01-25 09:00:00', NULL, TRUE),
    (15, 15, TIMESTAMP WITH TIME ZONE '2026-03-05 09:00:00', NULL, TRUE);

-- 5. Водители новых машин в рейсе — синхронно со своими машинами
UPDATE drivers SET status = 'ON_TRIP' WHERE id IN (10, 15);

-- 6. Маршруты: план машины 2 переходит в исполнение; новые маршруты для
--    машин 7, 11 и 15, которые теперь в рейсе
UPDATE routes SET route_status = 'IN_PROGRESS' WHERE vehicle_id = 2;

INSERT INTO routes (vehicle_id, route_name, route_coordinates, route_status) VALUES
    (7,  'Москва — Мытищи (Осташковское ш.)',
     '[{"lat":55.7558,"lng":37.6173},{"lat":55.7920,"lng":37.7000},{"lat":55.8440,"lng":37.7200}]'::jsonb,
     'IN_PROGRESS'),
    (11, 'Москва — Лыткарино (Новорязанское ш.)',
     '[{"lat":55.7558,"lng":37.6173},{"lat":55.6758,"lng":37.8946},{"lat":55.6600,"lng":37.8900},{"lat":55.6520,"lng":37.8830}]'::jsonb,
     'IN_PROGRESS'),
    (15, 'Москва — Щербинка (Симферопольское ш.)',
     '[{"lat":55.7558,"lng":37.6173},{"lat":55.6155,"lng":37.6046},{"lat":55.5960,"lng":37.6140}]'::jsonb,
     'IN_PROGRESS');

-- 7. Телеметрия: машина 2 теперь движется по маршруту — заменяем стояночные
--    показания на движение; для новых машин — согласованные стартовые
--    показания (движение ⇔ скорость > 0 и зажигание включено, ТЗ 4.7).
DELETE FROM telemetry WHERE vehicle_id = 2;
INSERT INTO telemetry (vehicle_id, latitude, longitude, speed, engine_rpm, engine_temperature,
                       coolant_temperature, fuel_level, fuel_consumption, battery_voltage, battery_ok,
                       mileage, oil_pressure, ignition_status, movement_status, warning, recorded_at) VALUES
    -- v2 MAN: движение по Новорязанскому шоссе (Москва — Коломна)
    (2, 55.5420, 38.4100, 60, 1620, 85.0, 83.0, 56.4, 26.6, 13.1, TRUE, 210448.0, 3.6, TRUE, TRUE,  NULL, now() - interval '2 minutes'),
    (2, 55.5284, 38.4570, 62, 1640, 86.0, 84.0, 55.8, 26.9, 13.1, TRUE, 210450.0, 3.6, TRUE, TRUE,  NULL, now()),
    -- v11 ГАЗель NEXT: движение по Новорязанскому шоссе
    (11, 55.6782, 37.8901, 50, 1680, 84.0, 82.0, 71.0, 17.1, 12.7, TRUE, 31238.0, 3.5, TRUE, TRUE,  NULL, now() - interval '2 minutes'),
    (11, 55.6650, 37.8880, 52, 1700, 86.0, 83.5, 70.6, 17.4, 12.7, TRUE, 31240.0, 3.5, TRUE, TRUE,  NULL, now()),
    -- v12 Hyundai: на обслуживании, двигатель выключен
    (12, 55.7031, 37.4238, 0, 0, 22.0, 20.0, 41.0, 0.0, 12.2, FALSE, 74118.0, 0.0, FALSE, FALSE, 'Техническая неисправность — на обслуживании', now() - interval '2 minutes'),
    (12, 55.7031, 37.4238, 0, 0, 22.0, 20.0, 41.0, 0.0, 12.2, FALSE, 74120.0, 0.0, FALSE, FALSE, 'Техническая неисправность — на обслуживании', now()),
    -- v13 Ford Transit: стоянка у склада, двигатель заглушен
    (13, 55.6710, 37.3020, 0, 0, 21.0, 19.0, 68.0, 0.0, 12.8, TRUE, 99868.0, 0.0, FALSE, FALSE, NULL, now() - interval '2 minutes'),
    (13, 55.6710, 37.3020, 0, 0, 21.0, 19.0, 68.0, 0.0, 12.8, TRUE, 99870.0, 0.0, FALSE, FALSE, NULL, now()),
    -- v14 Isuzu NQR: стоянка на площадке, заведён для предрейсового осмотра
    (14, 55.6560, 37.8460, 0, 680, 68.0, 64.0, 59.0, 0.0, 13.0, TRUE, 143558.0, 3.3, TRUE, FALSE, NULL, now() - interval '2 minutes'),
    (14, 55.6560, 37.8460, 0, 670, 70.0, 66.0, 58.8, 0.0, 13.0, TRUE, 143560.0, 3.3, TRUE, FALSE, NULL, now()),
    -- v15 Iveco EuroCargo: движение по Симферопольскому шоссе
    (15, 55.6012, 37.5580, 55, 1720, 85.0, 83.0, 63.5, 23.8, 12.9, TRUE, 68228.0, 3.4, TRUE, TRUE,  NULL, now() - interval '2 minutes'),
    (15, 55.5890, 37.5650, 57, 1750, 87.0, 84.5, 63.0, 24.1, 12.9, TRUE, 68230.0, 3.4, TRUE, TRUE,  NULL, now());
