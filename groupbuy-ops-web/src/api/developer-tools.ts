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
export interface CallEntry {
  id: string
  kind: string
  operation: string
  requestId: string
  relatedId: string | null
  httpStatus: number | null
  succeeded: boolean
  testMode: boolean
  elapsedMs: number
  code: string
  attempt: number | null
  outTradeNo: string | null
  orderId: string | null
  teamId: string | null
  eventId: string | null
  createdAt: string
}
export interface CallPage { items: CallEntry[]; nextBefore: string | null }
export interface Trace {
  team: { teamId: string; status: number; targetCount: number; completeCount: number; lockCount: number
    virtualCompleted: boolean; createdAt: string; changedAt: string; deadline: string } | null
  orders: { outTradeNo: string; orderId: string; status: number; createdAt: string; paidAt: string | null; refundAt: string | null }[]
  tasks: { eventId: string; taskType: number; status: number; attempts: number; createdAt: string; changedAt: string; nextAt: string | null }[]
  truncated: boolean
  calls: CallPage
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
  logs: (id: string, query: URLSearchParams, signal: AbortSignal) =>
    requestMerchant<CallPage>(path(id) + '/logs?' + query, { signal }),
  trace: (id: string, query: URLSearchParams, signal: AbortSignal) =>
    requestMerchant<Trace>(path(id) + '/trace?' + query, { signal }),
}
