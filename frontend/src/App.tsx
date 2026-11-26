import { Routes, Route } from 'react-router-dom'
import { HomePage } from './pages/HomePage'
import { FleetPage } from './pages/FleetPage'
import { DriversPage } from './pages/DriversPage'
import { RoutesPage } from './pages/RoutesPage'
import { AssistantPage } from './pages/AssistantPage'
import { TripHistoryPage } from './pages/TripHistoryPage'
import { MaintenancePage } from './pages/MaintenancePage'
import { OrdersPage } from './pages/OrdersPage'
import { OrderResultsPage } from './pages/OrderResultsPage'
import { SettingsPage } from './pages/SettingsPage'

/** Корневой компонент приложения: маршрутизация по страницам.
 *  Автомобили, водители и прочие данные приходят с бэкенда через api/client. */
export function App() {
  return (
    <Routes>
      <Route path="/" element={<HomePage />} />
      <Route path="/fleet" element={<FleetPage />} />
      <Route path="/drivers" element={<DriversPage />} />
      <Route path="/routes" element={<RoutesPage />} />
      <Route path="/assistant" element={<AssistantPage />} />
      <Route path="/trip-history" element={<TripHistoryPage />} />
      <Route path="/maintenance" element={<MaintenancePage />} />
      <Route path="/orders" element={<OrdersPage />} />
      <Route path="/order-results" element={<OrderResultsPage />} />
      <Route path="/settings" element={<SettingsPage />} />
    </Routes>
  )
}
