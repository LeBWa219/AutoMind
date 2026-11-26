-- Автопарк для демонстрации: 12 машин и 12 водителей, соответствие 1:1.
-- У каждой машины закреплён свой водитель, у каждого водителя — своя машина.
-- Ничего лишнего: пары «водитель — машина» полные и без дублей.

INSERT INTO drivers (full_name, phone, license_number, license_category, experience_years, employment_date, status)
VALUES
  ('Иванов Сергей Петрович',      '+7 (912) 345-67-01', '9900 112233', 'CE', 12, '2019-03-11', 'AVAILABLE'),
  ('Петров Андрей Николаевич',    '+7 (912) 345-67-02', '9901 223344', 'CE', 8,  '2020-06-01', 'ON_TRIP'),
  ('Сидоров Олег Викторович',     '+7 (912) 345-67-03', '9902 334455', 'C',  5,  '2021-02-15', 'AVAILABLE'),
  ('Кузнецов Дмитрий Павлович',   '+7 (912) 345-67-04', '9903 445566', 'CE', 15, '2018-04-20', 'ON_TRIP'),
  ('Смирнов Алексей Игоревич',    '+7 (912) 345-67-05', '9904 556677', 'C',  3,  '2022-09-05', 'AVAILABLE'),
  ('Волков Роман Витальевич',     '+7 (912) 345-67-06', '9905 667788', 'CE', 10, '2019-11-18', 'ON_TRIP'),
  ('Фёдоров Максим Андреевич',    '+7 (912) 345-67-07', '9906 778899', 'C',  6,  '2020-12-07', 'AVAILABLE'),
  ('Морозов Артём Сергеевич',     '+7 (912) 345-67-08', '9907 889900', 'CE', 14, '2017-08-14', 'ON_TRIP'),
  ('Николаев Виктор Олегович',    '+7 (912) 345-67-09', '9908 990011', 'C',  4,  '2022-03-21', 'AVAILABLE'),
  ('Захаров Павел Дмитриевич',    '+7 (912) 345-67-10', '9909 001122', 'CE', 9,  '2021-07-30', 'ON_TRIP'),
  ('Григорьев Станислав Юрьевич', '+7 (912) 345-67-11', '9910 112244', 'C',  7,  '2020-05-12', 'AVAILABLE'),
  ('Лебедев Кирилл Александрович','+7 (912) 345-67-12', '9911 223355', 'CE', 11, '2019-09-23', 'AVAILABLE')
ON CONFLICT (license_number) DO NOTHING;

-- Машины: 12 штук, каждая закреплена за «своим» водителем.
-- 7 машин в рейсе (IN_TRANSIT), 5 свободны (AVAILABLE).
INSERT INTO vehicles (registration_number, vin, brand, model, production_year, fuel_type,
                      fuel_consumption_rate, load_capacity, mileage, status, driver_id)
SELECT v.registration_number, v.vin, v.brand, v.model, v.production_year, v.fuel_type::fuel_type,
       v.fuel_consumption_rate, v.load_capacity, v.mileage, v.status::vehicle_status, d.id
FROM (VALUES
  ('А123ВС77', 'XW8ZZZ61ZJG123451', 'КАМАЗ', '5490 NEO',      2021, 'DIESEL', 32.0, 20000, 145320, 'IN_TRANSIT', '9900 112233'),
  ('В456ЕК77', 'XW8ZZZ61ZJG123452', 'ГАЗель', 'NEXT A21R33',  2022, 'DIESEL', 12.5, 1500,  88410,  'IN_TRANSIT', '9901 223344'),
  ('Е789МН77', 'XW8ZZZ61ZJG123453', 'MAN',    'TGS 33.480',   2020, 'DIESEL', 34.5, 26000, 210750, 'AVAILABLE',  '9902 334455'),
  ('К234РС77', 'XW8ZZZ61ZJG123454', 'Scania', 'R450 A4x2',    2019, 'DIESEL', 33.0, 24000, 265400, 'IN_TRANSIT', '9903 445566'),
  ('М567ТУ77', 'XW8ZZZ61ZJG123455', 'ГАЗель', 'NN',           2023, 'DIESEL', 11.0, 1600,  32500,  'AVAILABLE',  '9904 556677'),
  ('Н890ХА77', 'XW8ZZZ61ZJG123456', 'Volvo',  'FH16 750',     2021, 'DIESEL', 35.5, 28000, 178900, 'IN_TRANSIT', '9905 667788'),
  ('О123ИВ77', 'XW8ZZZ61ZJG123457', 'КАМАЗ', '6520',          2018, 'DIESEL', 38.0, 30000, 298600, 'AVAILABLE',  '9906 778899'),
  ('С456ГР77', 'XW8ZZZ61ZJG123458', 'DAF',    'XF 480',       2022, 'DIESEL', 32.5, 25000, 95120,  'IN_TRANSIT', '9907 889900'),
  ('Т789УЕ77', 'XW8ZZZ61ZJG123459', 'МАЗ',    '5440-M9',      2020, 'DIESEL', 31.0, 22000, 156300, 'AVAILABLE',  '9908 990011'),
  ('У234ЯВ77', 'XW8ZZZ61ZJG123460', 'Mercedes-Benz', 'Actros 1851', 2021, 'DIESEL', 33.5, 25000, 132080, 'IN_TRANSIT', '9909 001122'),
  ('Х567КЛ77', 'XW8ZZZ61ZJG123461', 'ГАЗель', 'NEXT A21R25',  2021, 'DIESEL', 12.0, 1500,  76940,  'AVAILABLE',  '9910 112244'),
  ('Ц890ЭН77', 'XW8ZZZ61ZJG123462', 'КАМАЗ', '54901',         2023, 'DIESEL', 30.5, 20500, 28700,  'AVAILABLE',  '9911 223355')
) AS v(registration_number, vin, brand, model, production_year, fuel_type,
      fuel_consumption_rate, load_capacity, mileage, status, license_number)
JOIN drivers d ON d.license_number = v.license_number
ON CONFLICT (registration_number) DO NOTHING;
