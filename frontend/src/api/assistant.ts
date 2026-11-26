/** Запросы к бэкенду: помощник планирования (AssistantService). */
import { apiClient } from './client'

export interface AssistantContext {
  drivers: number
  vehicles: number
  vehiclesInTransit: number
  vehiclesAvailable: number
  ordersToday: number
  unassignedOrders: number
}

export interface AssistantMessage {
  role: 'user' | 'assistant'
  content: string
}

export interface AssistantResponse {
  reply: string
  suggestions?: string[]
}

export const assistantApi = {
  async sendMessage(message: string, context?: AssistantContext): Promise<AssistantResponse> {
    return apiClient.post('/api/assistant/message', { message, context })
  },
}
