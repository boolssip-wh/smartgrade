import { clearSession, notify, session } from './session.js'

export async function api(path, options = {}) {
  const headers = new Headers(options.headers || {})
  if (session.token) {
    headers.set('Authorization', `Bearer ${session.token}`)
  }
  const isForm = options.body instanceof FormData
  if (options.body && !isForm && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json')
  }
  let response
  try {
    response = await fetch(path, {
      ...options,
      headers,
      body: options.body && !isForm && typeof options.body !== 'string'
        ? JSON.stringify(options.body)
        : options.body,
    })
  } catch (error) {
    if (error.name === 'AbortError') throw error
    throw new Error('请求无法到达服务，请检查统一网关（8080）是否运行；若已运行，请检查网络或代理')
  }
  const payload = await response.json().catch(() => ({
    code: -1,
    message: `请求失败（HTTP ${response.status}），请检查统一网关（8080）及对应服务日志`,
  }))
  if (response.status === 401) {
    clearSession()
  }
  if (!response.ok || payload.code !== 0) {
    const error = new Error(payload.message || '请求失败')
    error.traceId = payload.traceId
    error.status = response.status
    error.code = payload.code
    throw error
  }
  return payload.data
}

export async function fetchOriginalAnswer(batchId, answerId, signal) {
  let response
  try {
    response = await fetch(`/api/batches/${encodeURIComponent(batchId)}/answers/${encodeURIComponent(answerId)}/original`, {
      headers: { Authorization: `Bearer ${session.token}` }, signal, cache: 'no-store',
    })
  } catch (error) {
    if (error.name === 'AbortError') throw error
    throw new Error('请求无法到达服务，请检查统一网关（8080）是否运行；若已运行，请检查网络或代理')
  }
  if (response.status === 401) clearSession()
  if (!response.ok) {
    const payload = await response.json().catch(() => ({}))
    const error = new Error(payload.message || `原始文件读取失败（${response.status}）`)
    error.status = response.status
    error.traceId = payload.traceId
    throw error
  }
  const disposition = response.headers.get('Content-Disposition') || ''
  const encoded = disposition.match(/filename\*=UTF-8''([^;]+)/i)?.[1]
  let filename = `${answerId}.bin`
  try { filename = encoded ? decodeURIComponent(encoded) : disposition.match(/filename="([^"]+)"/i)?.[1] || filename } catch { /* use the safe fallback */ }
  return { filename, blob: await response.blob() }
}

// 普通 4xx 业务错误直接展示可操作原因；只有 5xx 系统异常附加可查日志的错误编号。
export function friendlyErrorMessage(error) {
  const message = error?.message || '操作失败'
  const status = Number(error?.status)
  if (error?.traceId && Number.isFinite(status) && status >= 500) {
    return `${message}（错误编号：${error.traceId}）`
  }
  return message
}

export async function guarded(action, success) {
  try {
    const result = await action()
    if (success) notify(success)
    return result
  } catch (error) {
    notify(friendlyErrorMessage(error), true)
    throw error
  }
}
