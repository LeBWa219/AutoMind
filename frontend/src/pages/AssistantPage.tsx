import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { assistantApi, type AssistantContext, type AssistantMessage } from '../api/assistant'

/** Шаблонные вопросы ассистента: раскрываются выпадающим списком.
 *  Содержимое чата формируется только после отправки сообщения — без предзаполненной переписки. */
const TEMPLATE_QUESTIONS = [
  'Кого лучше отправить на перевозку?',
  'Какие машины сейчас свободны?',
  'Какие машины сейчас в рейсе?',
  'Какая машина может перевезти 15 тонн?',
  'Распредели водителей на ближайшие рейсы',
  'Есть ли рейсы без назначенного водителя?',
  'Какие заказы на сегодня ещё не распределены?',
  'Какой автомобиль ближе всех к складу?',
  'У кого из водителей наибольший стаж?',
  'Какие машины требуют техобслуживания?',
  'Как распределить заказы по грузоподъёмности?',
  'Какие рейсы запланированы на эту неделю?',
  'Составь план загрузки парка на завтра',
  'Какой у нас средний расход топлива по парку?',
] as const

/** Страница «Ассистент»: переписка с помощником планирования перевозок.
 *  Общение ведётся по шаблонным вопросам из выпадающего списка или свободным текстом. */
export function AssistantPage() {
  const [messages, setMessages] = useState<AssistantMessage[]>([])
  const [input, setInput] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [context, setContext] = useState<AssistantContext | null>(null)
  const bottomRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    fetchContext().catch(() => undefined)
  }, [])

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [messages])

  async function fetchContext() {
    try {
      const res = await fetch('/api/assistant/context')
      if (res.ok) setContext(await res.json())
    } catch {
      // контекст необязателен
    }
  }

  async function send(text: string) {
    const value = text.trim()
    if (!value || busy) return
    setBusy(true)
    setError(null)
    setMessages((prev) => [...prev, { role: 'user', content: value }])
    setInput('')
    try {
      const res = await assistantApi.sendMessage(value, context ?? undefined)
      setMessages((prev) => [...prev, { role: 'assistant', content: res.reply }])
    } catch {
      setMessages((prev) => [
        ...prev,
        { role: 'assistant', content: 'Не удалось связаться с сервером ассистента. Проверьте, запущен ли бэкенд.' },
      ])
      setError('Сервер ассистента недоступен')
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="mx-auto w-full max-w-[960px]">
      <header className="mb-5 flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-[20px] font-semibold">Ассистент</h1>
          <p className="text-[13px] text-automind-gray">
            Помощник планирования перевозок: спросите о водителях, машинах или заказах
          </p>
        </div>
        {context && (
          <div className="flex gap-4 text-[12px] text-automind-gray">
            <span>Водителей: <b className="text-automind-ink">{context.drivers}</b></span>
            <span>Машин: <b className="text-automind-ink">{context.vehicles}</b></span>
            <span>В рейсе: <b className="text-automind-ink">{context.vehiclesInTransit}</b></span>
          </div>
        )}
      </header>

      <section className="rounded-2xl border border-automind-gray/30 bg-white p-5 shadow-sm">
        <label className="mb-1.5 block text-[13px] font-medium" htmlFor="assistant-question-select">
          Выберите вопрос из списка
        </label>
        <div className="flex flex-wrap items-center gap-2.5">
          <select
            id="assistant-question-select"
            value=""
            disabled={busy}
            onChange={(e) => {
              const question = e.target.value
              if (question) void send(question)
              e.target.value = ''
            }}
            className="h-10 min-w-[280px] flex-1 rounded-lg border border-automind-gray/40 bg-white px-3 text-[13px] outline-none transition-colors focus:border-automind-dark disabled:opacity-50"
          >
            <option value="" disabled>
              Шаблонные вопросы ({TEMPLATE_QUESTIONS.length})
            </option>
            {TEMPLATE_QUESTIONS.map((q) => (
              <option key={q} value={q}>
                {q}
              </option>
            ))}
          </select>
          {messages.length > 0 && (
            <button
              type="button"
              onClick={() => setMessages([])}
              className="h-10 rounded-lg border border-automind-gray/40 px-4 text-[13px] font-medium hover:bg-automind-light"
            >
              Очистить
            </button>
          )}
        </div>
      </section>

      <section className="mt-4 rounded-2xl border border-automind-gray/30 bg-white shadow-sm">
        <div className="min-h-[320px] max-h-[520px] overflow-y-auto p-5">
          {messages.length === 0 ? (
            <p className="py-16 text-center text-[13px] text-automind-gray">
              Выберите вопрос из списка выше или напишите свой — переписка появится здесь
            </p>
          ) : (
            <div className="flex flex-col gap-3">
              {messages.map((m, i) => (
                <div key={i} className={m.role === 'user' ? 'flex justify-end' : 'flex justify-start'}>
                  <div
                    className={
                      m.role === 'user'
                        ? 'max-w-[80%] rounded-2xl bg-automind-dark px-4 py-2.5 text-[13px] text-white'
                        : 'max-w-[80%] rounded-2xl bg-automind-light px-4 py-2.5 text-[13px] text-automind-ink'
                    }
                  >
                    {m.content}
                  </div>
                </div>
              ))}
              {busy && <p className="text-[13px] text-automind-gray">Ассистент печатает…</p>}
              <div ref={bottomRef} />
            </div>
          )}
        </div>
        <form
          onSubmit={(e: FormEvent) => {
            e.preventDefault()
            void send(input)
          }}
          className="flex items-center gap-2.5 border-t border-automind-gray/30 p-4"
        >
          <input
            value={input}
            onChange={(e) => setInput(e.target.value)}
            placeholder="Напишите свой вопрос…"
            className="h-10 flex-1 rounded-lg border border-automind-gray/40 px-3 text-[13px] outline-none transition-colors focus:border-automind-dark"
          />
          <button
            type="submit"
            disabled={busy || !input.trim()}
            className="h-10 rounded-lg bg-automind-dark px-5 text-[13px] font-medium text-white disabled:opacity-40"
          >
            Отправить
          </button>
        </form>
      </section>
      {error && <p className="mt-3 text-[13px] text-automind-red">{error}</p>}
    </div>
  )
}
