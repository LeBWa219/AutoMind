import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { tripApi } from '../api/trips'
import type { Trip } from '../api/types'

/** Результаты перевозок: история выполненных рейсов. */
export function OrderResultsPage() {
  const [trips, setTrips] = useState<Trip[]>([])
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    load()
  }, [])

  async function load() {
    try {
      setError(null)
      setTrips(await tripApi.getTrips())
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Не удалось загрузить рейсы')
    }
  }

  const completed = trips.filter((t) => t.status === 'COMPLETED')

  return (
    <div className="mx-auto w-full max-w-[1100px]">
      <header className="mb-5">
        <h1 className="text-[20px] font-semibold">Результаты перевозок</h1>
        <p className="text-[13px] text-automind-gray">Выполненные рейсы: маршрут, транспорт, время</p>
      </header>
      {error && <p className="rounded-lg bg-automind-red/10 px-4 py-3 text-[13px] text-automind-red">{error}</p>}
      <div className="rounded-2xl border border-automind-gray/30 bg-white shadow-sm">
        <table className="w-full text-left text-[13px]">
          <thead>
            <tr className="border-b border-automind-gray/30 text-[12px] text-automind-gray">
              <th className="px-4 py-3 font-medium">Рейс</th>
              <th className="px-4 py-3 font-medium">Маршрут</th>
              <th className="px-4 py-3 font-medium">Транспорт</th>
              <th className="px-4 py-3 font-medium">Водитель</th>
              <th className="px-4 py-3 font-medium">Период</th>
              <th className="px-4 py-3 font-medium">Статус</th>
            </tr>
          </thead>
          <tbody>
            {completed.map((t) => (
              <tr key={t.id} className="border-b border-automind-gray/20 last:border-0">
                <td className="px-4 py-3 font-medium">#{t.id}</td>
                <td className="px-4 py-3">{t.route?.name ?? '—'}</td>
                <td className="px-4 py-3">
                  {t.vehicle ? `${t.vehicle.brand} ${t.vehicle.model} · ${t.vehicle.registrationNumber}` : '—'}
                </td>
                <td className="px-4 py-3">{t.driver?.fullName ?? '—'}</td>
                <td className="px-4 py-3">
                  {t.departureTime?.slice(0, 10)} — {t.arrivalTime?.slice(0, 10) ?? '—'}
                </td>
                <td className="px-4 py-3">
                  <span className="rounded-full bg-automind-green/15 px-2.5 py-0.5 text-[11px] text-automind-green">
                    Завершён
                  </span>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        {completed.length === 0 && !error && (
          <p className="px-4 py-8 text-center text-[13px] text-automind-gray">Пока нет выполненных рейсов</p>
        )}
      </div>
      <Link to="/trip-history" className="mt-4 inline-block text-[13px] font-medium text-automind-blue hover:underline">
        Полная история рейсов →
      </Link>
    </div>
  )
}

/** Компактный виджет ассистента на дашборде: быстрый доступ без перехода на страницу.
 *  Открывается по кнопке, вопросы выбираются из выпадающего списка. */
export function MiniAssistant({ vehicles, drivers }: { vehicles: unknown[]; drivers: unknown[] }) {
  const [open, setOpen] = useState(false)
  const [answer, setAnswer] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const QUICK_QUESTIONS = [
    'Кого лучше отправить на перевозку?',
    'Какие машины сейчас свободны?',
    'Какие машины сейчас в рейсе?',
    'Распредели водителей на ближайшие рейсы',
  ] as const

  async function ask(question: string) {
    setBusy(true)
    try {
      const res = await fetch('/api/assistant/message', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          message: question,
          context: { drivers: drivers.length, vehicles: vehicles.length },
        }),
      })
      const data = await res.json()
      setAnswer(data.reply ?? 'Ответа нет')
    } catch {
      setAnswer('Сервер ассистента недоступен')
    } finally {
      setBusy(false)
    }
  }

  if (!open) {
    return (
      <section className="rounded-2xl border border-automind-gray/30 bg-white p-5 shadow-sm">
        <h2 className="mb-2 text-[15px] font-semibold">Ассистент</h2>
        <p className="mb-3 text-[13px] text-automind-gray">Быстрые подсказки по автопарку</p>
        <button
          onClick={() => setOpen(true)}
          className="inline-block rounded-lg border border-automind-dark px-4 py-2.5 text-[13px] font-medium text-automind-dark"
        >
          Открыть ассистента
        </button>
      </section>
    )
  }

  return (
    <section className="rounded-2xl border border-automind-gray/30 bg-white p-5 shadow-sm">
      <div className="mb-3 flex items-center justify-between">
        <h2 className="text-[15px] font-semibold">Ассистент</h2>
        <button onClick={() => setOpen(false)} className="text-automind-gray hover:text-automind-ink">
          ✕
        </button>
      </div>
      <select
        value=""
        disabled={busy}
        onChange={(e) => {
          const q = e.target.value
          if (q) void ask(q)
          e.target.value = ''
        }}
        className="mb-3 h-10 w-full rounded-lg border border-automind-gray/40 bg-white px-3 text-[13px] outline-none focus:border-automind-dark"
      >
        <option value="" disabled>
          Выберите вопрос
        </option>
        {QUICK_QUESTIONS.map((q) => (
          <option key={q} value={q}>
            {q}
          </option>
        ))}
      </select>
      {busy && <p className="text-[13px] text-automind-gray">Ассистент думает…</p>}
      {answer && !busy && <p className="rounded-lg bg-automind-light p-3 text-[13px]">{answer}</p>}
      <Link to="/assistant" className="mt-3 block text-[13px] font-medium text-automind-blue hover:underline">
        Открыть полную страницу →
      </Link>
    </section>
  )
}
