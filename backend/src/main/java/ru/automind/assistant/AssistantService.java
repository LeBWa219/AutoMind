package ru.automind.assistant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import ru.automind.driver.Driver;
import ru.automind.driver.DriverRepository;
import ru.automind.order.TransportOrder;
import ru.automind.order.TransportOrderRepository;
import ru.automind.trip.Trip;
import ru.automind.trip.TripRepository;
import ru.automind.vehicle.Vehicle;
import ru.automind.vehicle.VehicleRepository;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Сервис помощника планирования перевозок.
 *
 * <p>Отвечает на вопросы о состоянии автопарка: кто свободен, кто в рейсе,
 * кого отправить на перевозку, как распределить водителей. Работает без
 * внешних AI-провайдеров — правила + живые данные из БД (см. ТЗ 5.6).</p>
 */
@RestController
@RequestMapping("/api/assistant")
public class AssistantService {

    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);

    private final VehicleRepository vehicles;
    private final DriverRepository drivers;
    private final TransportOrderRepository orders;
    private final TripRepository trips;

    public AssistantService(VehicleRepository vehicles,
                            DriverRepository drivers,
                            TransportOrderRepository orders,
                            TripRepository trips) {
        this.vehicles = vehicles;
        this.drivers = drivers;
        this.orders = orders;
        this.trips = trips;
    }

    /** Контекст автопарка для интерфейса ассистента. */
    @GetMapping("/context")
    public Map<String, Object> context() {
        List<Vehicle> allVehicles = vehicles.findAll();
        long inTransit = allVehicles.stream().filter(v -> v.getStatus() == Vehicle.VehicleStatus.IN_TRANSIT).count();
        long available = allVehicles.stream().filter(v -> v.getStatus() == Vehicle.VehicleStatus.AVAILABLE).count();
        LocalDate today = LocalDate.now();
        List<TransportOrder> todays = orders.findByCreatedAtBetween(today.atStartOfDay(), today.plusDays(1).atStartOfDay());
        long unassigned = todays.stream().filter(o -> o.getVehicle() == null).count();
        return Map.of(
                "drivers", drivers.count(),
                "vehicles", allVehicles.size(),
                "vehiclesInTransit", inTransit,
                "vehiclesAvailable", available,
                "ordersToday", todays.size(),
                "unassignedOrders", unassigned);
    }

    /**
     * Запрос к ассистенту: тело { "message": string, "context"?: object }.
     * Возвращает { "reply": string } — готовый текст ответа.
     */
    @PostMapping("/message")
    public ResponseEntity<Map<String, Object>> message(@RequestBody Map<String, Object> body) {
        String message = String.valueOf(body.getOrDefault("message", "")).trim();
        if (message.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("reply", "Задайте вопрос о водителях, машинах или заказах."));
        }
        String reply;
        try {
            reply = plan(message.toLowerCase(Locale.ROOT));
        } catch (Exception e) {
            log.error("assistant failed", e);
            reply = "Не удалось обработать запрос: " + e.getMessage();
        }
        return ResponseEntity.ok(Map.of("reply", reply));
    }

    // ------------------------------------------------------------------
    //  Правила: сопоставляем вопрос со сценариями и отвечаем данными из БД
    // ------------------------------------------------------------------

    private String plan(String q) {
        // 1. Свободные / занятые машины
        if (containsAny(q, "свободн", "простаива", "доступны") && containsAny(q, "машин", "автомоб", "транспор", "техник")) {
            return freeVehiclesAnswer();
        }
        // 2. Машины в рейсе
        if (containsAny(q, "рейс") && containsAny(q, "машин", "автомоб", "транспорт", "кто", "какие")) {
            return inTransitAnswer();
        }
        // 3. Грузоподъёмность
        java.util.regex.Matcher m = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*(?:т|тонн|тонны|тонн[^а-я])").matcher(q);
        if (m.find()) {
            double tons = Double.parseDouble(m.group(1).replace(',', '.'));
            return capacityAnswer(tons);
        }
        if (containsAny(q, "грузоподъ", "тонн")) {
            return capacityAnswer(null);
        }
        // 4. Распределение водителей
        if (containsAny(q, "распредели", "назнач", "поставь") ||
                (containsAny(q, "кого") && containsAny(q, "перевоз", "рейс", "отправ"))) {
            return assignmentAnswer();
        }
        // 5. Заказы без машины / нераспределённые
        if (containsAny(q, "без " ) || containsAny(q, "не назначен", "нераспредел", "не распредел") ) {
            return unassignedAnswer();
        }
        // 6. Заказы на сегодня
        if (containsAny(q, "сегодня") && containsAny(q, "заказ", "заявк")) {
            return ordersTodayAnswer();
        }
        // 7. Водители: стаж / кто есть
        if (containsAny(q, "стаж") || (containsAny(q, "водител") && containsAny(q, "кто", "какие", "список"))) {
            return driversAnswer();
        }
        // 8. Ближайший к складу — берём свободные с минимальным пробегом за смену
        if (containsAny(q, "ближе", "рядом", "склад")) {
            return nearestAnswer();
        }
        // 9. Техобслуживание
        if (containsAny(q, "техобсл", "ремонт", "сервис", "обслуживан")) {
            return maintenanceAnswer();
        }
        // 10. Рейсы на неделю / план загрузки
        if (containsAny(q, "недел", "завтра", "план", "загрузк")) {
            return weekPlanAnswer();
        }
        // 11. Топливо / расход
        if (containsAny(q, "топлив", "расход")) {
            return fuelAnswer();
        }
        // 12. Сводка по умолчанию
        return summaryAnswer(q);
    }

    private String freeVehiclesAnswer() {
        List<Vehicle> free = vehicles.findByStatus(Vehicle.VehicleStatus.AVAILABLE);
        if (free.isEmpty()) {
            return "Сейчас нет свободных машин — все в рейсе или на обслуживании.";
        }
        StringBuilder sb = new StringBuilder("Свободные машины: ").append(free.size()).append(" шт.\n");
        for (Vehicle v : free) {
            sb.append("— ").append(v.getBrand()).append(' ').append(v.getModel())
              .append(" (" ).append(v.getRegistrationNumber()).append("), ")
              .append("грузоподъёмность ").append(v.getLoadCapacity() != null ? v.getLoadCapacity() : "н/д")
              .append(" кг");
            if (v.getDriver() != null) {
                sb.append(", водитель ").append(v.getDriver().getFullName());
            }
            sb.append('\n');
        }
        return sb.toString().trim();
    }

    private String inTransitAnswer() {
        List<Vehicle> busy = vehicles.findByStatus(Vehicle.VehicleStatus.IN_TRANSIT);
        if (busy.isEmpty()) {
            return "Сейчас в рейсе никого нет — весь доступный транспорт свободен.";
        }
        StringBuilder sb = new StringBuilder("В рейсе: ").append(busy.size()).append(" машин.\n");
        for (Vehicle v : busy) {
            sb.append("— ").append(v.getBrand()).append(' ').append(v.getModel())
              .append(" (").append(v.getRegistrationNumber()).append('")');
            if (v.getDriver() != null) {
                sb.append(", водитель ").append(v.getDriver().getFullName());
            }
            sb.append('\n');
        }
        return sb.toString().trim();
    }

    private String capacityAnswer(Double tons) {
        List<Vehicle> free = vehicles.findByStatus(Vehicle.VehicleStatus.AVAILABLE);
        List<Vehicle> fit = new ArrayList<>();
        for (Vehicle v : free) {
            if (v.getLoadCapacity() == null) continue;
            if (tons == null || v.getLoadCapacity() >= tons * 1000) {
                fit.add(v);
            }
        }
        if (fit.isEmpty()) {
            return tons != null
                    ? "Свободных машин с грузоподъёмностью от " + tons + " т сейчас нет. Можно подождать завершения рейса или разбить груз на две машины."
                    : "Нет данных о грузоподъёмности свободных машин.";
        }
        Vehicle best = fit.stream()
                .filter(v -> v.getLoadCapacity() != null)
                .min((a, b) -> Double.compare(a.getLoadCapacity(), b.getLoadCapacity()))
                .orElse(fit.get(0));
        StringBuilder sb = new StringBuilder("Подходят ").append(fit.size()).append(" машин.\n");
        for (Vehicle v : fit) {
            sb.append("— ").append(v.getBrand()).append(' ').append(v.getModel())
              .append(" (").append(v.getRegistrationNumber()).append("), ")
              .append(v.getLoadCapacity() / 1000.0).append(" т");
            if (v.getDriver() != null) {
                sb.append(", водитель ").append(v.getDriver().getFullName());
            }
            sb.append('\n');
        }
        sb.append("Оптимально: ").append(best.getBrand()).append(' ').append(best.getModel())
          .append(" (").append(best.getRegistrationNumber()).append(") — минимальный запас по грузоподъёмности, экономнее по топливу.");
        return sb.toString();
    }

    private String assignmentAnswer() {
        List<Vehicle> free = vehicles.findByStatus(Vehicle.VehicleStatus.AVAILABLE);
        List<TransportOrder> pending = orders.findByStatus(TransportOrder.OrderStatus.NEW);
        if (pending.isEmpty()) {
            return "Новых заказов нет — распределять нечего. Все заявки уже в работе.";
        }
        if (free.isEmpty()) {
            return "Свободных машин нет, распределение пока невозможно. Машины вернутся из рейсов — повторите запрос позже.";
        }
        StringBuilder sb = new StringBuilder("К распределению: ").append(pending.size())
                .append(" заказов, свободных машин: ").append(free.size()).append(".\n");
        int pairs = Math.min(pending.size(), free.size());
        for (int i = 0; i < pairs; i++) {
            TransportOrder o = pending.get(i);
            Vehicle v = bestVehicleFor(o, free);
            sb.append("— Заказ №").append(o.getId());
            if (o.getCargoWeight() != null) {
                sb.append(" (").append(o.getCargoWeight()).append(" кг)");
            }
            sb.append(" → ").append(v.getBrand()).append(' ').append(v.getModel())
              .append(" (").append(v.getRegistrationNumber()).append('")');
            if (v.getDriver() != null) {
                sb.append(", водитель ").append(v.getDriver().getFullName());
            }
            sb.append('\n');
            free.remove(v);
        }
        if (pending.size() > pairs) {
            sb.append("Оставшихся ").append(pending.size() - pairs)
              .append(" заказ(ов) распределите после возврата машин из рейсов.");
        }
        return sb.toString().trim();
    }

    private Vehicle bestVehicleFor(TransportOrder order, List<Vehicle> free) {
        Vehicle best = null;
        double bestCapacity = Double.MAX_VALUE;
        double need = order.getCargoWeight() != null ? order.getCargoWeight() : 0;
        for (Vehicle v : free) {
            double cap = v.getLoadCapacity() != null ? v.getLoadCapacity() : Double.MAX_VALUE;
            if (cap >= need && cap < bestCapacity) {
                best = v;
                bestCapacity = cap;
            }
        }
        return best != null ? best : free.get(0);
    }

    private String unassignedAnswer() {
        List<TransportOrder> all = orders.findAll();
        List<TransportOrder> unassigned = new ArrayList<>();
        for (TransportOrder o : all) {
            if (o.getVehicle() == null && o.getStatus() != TransportOrder.OrderStatus.CANCELLED
                    && o.getStatus() != TransportOrder.OrderStatus.DELIVERED) {
                unassigned.add(o);
            }
        }
        if (unassigned.isEmpty()) {
            return "Все активные заказы распределены по машинам.";
        }
        StringBuilder sb = new StringBuilder("Заказов без машины: ").append(unassigned.size()).append(".\n");
        for (TransportOrder o : unassigned) {
            sb.append("— №").append(o.getId());
            if (o.getCargoDescription() != null) {
                sb.append(": ").append(o.getCargoDescription());
            }
            if (o.getCargoWeight() != null) {
                sb.append(", ").append(o.getCargoWeight()).append(" кг");
            }
            sb.append('\n');
        }
        return sb.toString().trim();
    }

    private String ordersTodayAnswer() {
        LocalDate today = LocalDate.now();
        List<TransportOrder> todays = orders.findByCreatedAtBetween(today.atStartOfDay(), today.plusDays(1).atStartOfDay());
        if (todays.isEmpty()) {
            return "За сегодня новых заказов нет.";
        }
        StringBuilder sb = new StringBuilder("Заказов за сегодня: ").append(todays.size()).append(".\n");
        for (TransportOrder o : todays) {
            sb.append("— №").append(o.getId());
            if (o.getCargoDescription() != null) {
                sb.append(": ").append(o.getCargoDescription());
            }
            sb.append(", статус: ").append(o.getStatus()).append('\n');
        }
        return sb.toString().trim();
    }

    private String driversAnswer() {
        List<Driver> all = drivers.findAll();
        if (all.isEmpty()) {
            return "Водители в базе не найдены.";
        }
        List<Driver> sorted = new ArrayList<>(all);
        sorted.sort((a, b) -> Integer.compare(
                b.getExperienceYears() != null ? b.getExperienceYears() : 0,
                a.getExperienceYears() != null ? a.getExperienceYears() : 0));
        StringBuilder sb = new StringBuilder("Водителей в парке: ").append(all.size()).append(". По стажу:\n");
        int limit = Math.min(sorted.size(), 10);
        for (int i = 0; i < limit; i++) {
            Driver d = sorted.get(i);
            sb.append("— ").append(d.getFullName())
              .append(", стаж ").append(d.getExperienceYears() != null ? d.getExperienceYears() : 0).append(" лет");
            if (d.getStatus() != null) {
                sb.append(", ").append(driverStatusLabel(d.getStatus().name()));
            }
            Vehicle v = d.getVehicle();
            if (v != null) {
                sb.append(", машина ").append(v.getBrand()).append(' ').append(v.getModel());
            }
            sb.append('\n');
        }
        return sb.toString().trim();
    }

    private String nearestAnswer() {
        List<Vehicle> free = vehicles.findByStatus(Vehicle.VehicleStatus.AVAILABLE);
        if (free.isEmpty()) {
            return "Свободных машин нет — подсказать ближайшую к складу не могу.";
        }
        Vehicle best = free.stream()
                .filter(v -> v.getMileage() != null)
                .min((a, b) -> Double.compare(a.getMileage(), b.getMileage()))
                .orElse(free.get(0));
        return "Из свободных машин ближе всех к базе, судя по минимальному пробегу за смену: "
                + best.getBrand() + " " + best.getModel() + " (" + best.getRegistrationNumber() + ")"
                + (best.getDriver() != null ? ", водитель " + best.getDriver().getFullName() + "." : ".");
    }

    private String maintenanceAnswer() {
        List<Vehicle> inService = vehicles.findByStatus(Vehicle.VehicleStatus.MAINTENANCE);
        if (inService.isEmpty()) {
            return "Машин на техобслуживании сейчас нет — весь парк в строю.";
        }
        StringBuilder sb = new StringBuilder("На техобслуживании: ").append(inService.size()).append(" машин.\n");
        for (Vehicle v : inService) {
            sb.append("— ").append(v.getBrand()).append(' ').append(v.getModel())
              .append(" (").append(v.getRegistrationNumber()).append("), пробег ")
              .append(v.getMileage() != null ? v.getMileage() : "н/д").append(" км\n");
        }
        return sb.toString().trim();
    }

    private String weekPlanAnswer() {
        List<Trip> upcoming = trips.findByStatus(Trip.TripStatus.PLANNED);
        if (upcoming.isEmpty()) {
            return "Запланированных рейсов на ближайшую неделю нет — при появлении заявок составлю план загрузки парка.";
        }
        StringBuilder sb = new StringBuilder("Запланировано рейсов: ").append(upcoming.size()).append(".\n");
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd.MM");
        for (Trip t : upcoming) {
            sb.append("— ");
            if (t.getDepartureTime() != null) {
                sb.append(t.getDepartureTime().toLocalDate().format(fmt)).append(": ");
            }
            sb.append(t.getRoute() != null ? t.getRoute().getName() : "маршрут не указан");
            if (t.getVehicle() != null) {
                sb.append(", ").append(t.getVehicle().getBrand()).append(' ').append(t.getVehicle().getModel());
            }
            if (t.getDriver() != null) {
                sb.append(", водитель ").append(t.getDriver().getFullName());
            }
            sb.append('\n');
        }
        return sb.toString().trim();
    }

    private String fuelAnswer() {
        List<Vehicle> all = vehicles.findAll();
        double avg = all.stream()
                .filter(v -> v.getFuelConsumptionRate() != null && v.getFuelConsumptionRate() > 0)
                .mapToDouble(Vehicle::getFuelConsumptionRate)
                .average()
                .orElse(0);
        if (avg == 0) {
            return "Нет данных о расходе топлива по парку.";
        }
        Vehicle most = all.stream()
                .filter(v -> v.getFuelConsumptionRate() != null)
                .max((a, b) -> Double.compare(a.getFuelConsumptionRate(), b.getFuelConsumptionRate()))
                .orElse(null);
        Vehicle least = all.stream()
                .filter(v -> v.getFuelConsumptionRate() != null && v.getFuelConsumptionRate() > 0)
                .min((a, b) -> Double.compare(a.getFuelConsumptionRate(), b.getFuelConsumptionRate()))
                .orElse(null);
        StringBuilder sb = new StringBuilder("Средний расход по парку: ")
                .append(String.format(Locale.ROOT, "%.1f", avg)).append(" л/100 км.\n");
        if (most != null) {
            sb.append("Самый высокий: ").append(most.getBrand()).append(' ').append(most.getModel())
              .append(" — ").append(String.format(Locale.ROOT, "%.1f", most.getFuelConsumptionRate())).append(" л/100 км.\n");
        }
        if (least != null) {
            sb.append("Самый экономичный: ").append(least.getBrand()).append(' ').append(least.getModel())
              .append(" — ").append(String.format(Locale.ROOT, "%.1f", least.getFuelConsumptionRate())).append(" л/100 км.");
        }
        return sb.toString();
    }

    private String summaryAnswer(String q) {
        long total = vehicles.count();
        long free = vehicles.findByStatus(Vehicle.VehicleStatus.AVAILABLE).size();
        long inTransit = vehicles.findByStatus(Vehicle.VehicleStatus.IN_TRANSIT).size();
        long driversCount = drivers.count();
        return "Я помощник планирования перевозок. Сейчас в парке: " + total
                + " машин (свободно " + free + ", в рейсе " + inTransit + "), водителей — " + driversCount + ".\n"
                + "Спросите, например: «Какие машины сейчас свободны?», «Кого лучше отправить на перевозку?», "
                + "«Какая машина может перевезти 15 тонн?», «Какие машины требуют техобслуживания?».";
    }

    private String driverStatusLabel(String code) {
        return switch (code) {
            case "AVAILABLE" -> "свободен";
            case "ON_TRIP" -> "в рейсе";
            case "REST" -> "на отдыхе";
            case "SICK", "VACATION" -> "не в строю";
            default -> code;
        };
    }

    private static boolean containsAny(String q, String... keys) {
        for (String k : keys) {
            if (q.contains(k)) {
                return true;
            }
        }
        return false;
    }
}
