import { requestMerchant } from './merchant'

export interface ServiceCheck {
  operation: string
  required: boolean
  configured: boolean
  passed: boolean | null
  code: string | null
  checkedAt: string | null
}
export interface Readiness {
  lastAuthenticatedAt: string | null
  signingReady: boolean
  testConfigured: boolean
  testApproved: boolean
  checks: ServiceCheck[]
}
export interface TestTarget {
  testUrl: string | null
  testApproved: boolean
  testConfigured: boolean
}
export interface ProbeResult {
  requestId: string
  operation: string
  passed: boolean
  code: string
  httpStatus: number | null
  elapsedMs: number
  summary: string
}
export interface SimulationStep {
  eventId: string
  action: string
  orders: string[]
  httpStatus: number
  code: string
  elapsedMs: number
}
const path = (id: string) => `/developer-malls/${encodeURIComponent(id)}/tools`
export const toolsApi = {
  readiness: (id: string, signal: AbortSignal) => requestMerchant<Readiness>(path(id) + '/readiness', { signal }),
  target: (id: string, signal: AbortSignal) => requestMerchant<TestTarget>(path(id) + '/target', { signal }),
  save: (id: string, testUrl: string, signal: AbortSignal) =>
    requestMerchant<TestTarget>(path(id) + '/target', { signal, method: 'PUT', body: { testUrl } }),
  probe: (id: string, body: object, signal: AbortSignal) =>
    requestMerchant<ProbeResult>(path(id) + '/probe', { signal, method: 'POST', body }),
  simulate: (id: string, scenario: string, signal: AbortSignal) =>
    requestMerchant<SimulationStep[]>(path(id) + '/simulate', { signal, method: 'POST', body: { scenario } }),
}
