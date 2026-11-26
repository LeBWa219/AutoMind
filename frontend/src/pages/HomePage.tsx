import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { fleetApi } from '../api/fleet'
import { orderApi } from '../api/orders'
import { MiniAssistant } from './OrderResultsPage'
import type { Driver, Vehicle } from '../api/types'

/** Статистика для карточек дашборда. */
interface DashboardStats {
  totalVehicles: number
  availableVehicles: number
  totalDrivers: number
  activeTrips: number
}

/** Главная страница: сводный дашборд по автопарку. */
export function HomePage() {
  const [stats, setStats] = useState<DashboardStats | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [vehicles, setVehicles] = useState<Vehicle[]>([])
  const [drivers, setDrivers] = useState<Driver[]>([])

  useEffect(() => {
    loadStats()
  }, [])

  async function loadStats() {
    try {
      setError(null)
      const [vs, ds] = await Promise.all([fleetApi.getVehicles(), fleetApi.getDrivers()])
      setVehicles(vs)
      setDrivers(ds)
      const activeTrips = vs.filter((v) => v.status === 'IN_TRANSIT').length
      setStats({
        totalVehicles: vs.length,
        availableVehicles: vs.filter((v) => v.status === 'AVAILABLE').length,
        totalDrivers: ds.length,
        activeTrips,
      })
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Не удалось загрузить данные')
    }
  }

  const cards = stats
    ? [
        { label: 'Автомобилей всего', value: stats.totalVehicles, to: '/fleet' },
        { label: 'Свободно', value: stats.availableVehicles, to: '/fleet' },
        { label: 'Водителей', value: stats.totalDrivers, to: '/drivers' },
        { label: 'В рейсе', value: stats.activeTrips, to: '/fleet' },
      ]
    : []

  return (
    <div>
      <header className="mb-6">
        <h1 className="text-[22px] font-semibold">Дашборд</h1>
        <p className="text-[13px] text-automind-gray">Состояние автопарка на текущий момент</p>
      </header>

      {error && <p className="mb-4 rounded-lg bg-automind-red/10 px-4 py-3 text-[13px] text-automind-red">{error}</p>}

      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
        {cards.map((c) => (
          <Link
            key={c.label}
            to={c.to}
            className="rounded-2xl border border-automind-gray/30 bg-white p-5 shadow-sm transition-shadow hover:shadow-md"
          >
            <p className="text-[12px] text-automind-gray">{c.label}</p>
            <p className="mt-1.5 text-[28px] font-semibold">{c.value}</p>
          </Link>
        ))}
      </div>

      <div className="mt-6 grid grid-cols-1 gap-4 lg:grid-cols-3">
        <section className="rounded-2xl border border-automind-gray/30 bg-white p-5 shadow-sm">
          <h2 className="mb-3 text-[15px] font-semibold">Автомобили</h2>
          <ul className="space-y-2.5">
            {vehicles.slice(0, 6).map((v) => (
              <li key={v.id} className="flex items-center justify-between text-[13px]">
                <span>
                  {v.brand} {v.model} · {v.registrationNumber}
                </span>
                <span
                  className={
                    v.status === 'IN_TRANSIT'
                      ? 'rounded-full bg-automind-warn/15 px-2.5 py-0.5 text-[11px] text-automind-warn'
                      : v.status === 'AVAILABLE'
                        ? 'rounded-full bg-automind-green/15 px-2.5 py-0.5 text-[11px] text-automind-green'
                        : 'rounded-full bg-automind-gray/20 px-2.5 py-0.5 text-[11px] text-automind-gray'
                  }
                >
                  {v.status === 'IN_TRANSIT' ? 'В рейсе' : v.status === 'AVAILABLE' ? 'Свободен' : 'В сервисе'}
                </span>
              </li>
            ))}
          </ul>
          <Link to="/fleet" className="mt-4 block text-[13px] font-medium text-automind-blue hover:underline">
            Все автомобили →
          </Link>
        </section>

        <section className="rounded-2xl border border-automind-gray/30 bg-white p-5 shadow-sm">
          <h2 className="mb-3 text-[15px] font-semibold">Заказы на перевозку</h2>
          <p className="mb-3 text-[13px] text-automind-gray">
            Создайте заявку и подберите транспорт под груз и маршрут
          </p>
          <Link
            to="/orders"
            className="inline-block rounded-lg bg-automind-dark px-4 py-2.5 text-[13px] font-medium text-white"
          >
            Новая заявка
          </Link>
          <Link to="/order-results" className="mt-3 block text-[13px] font-medium text-automind-blue hover:underline">
            Результаты перевозок →
          </Link>
        </section>

        <MiniAssistant vehicles={vehicles} drivers={drivers} />
      </div>
    </div>
  )
}
