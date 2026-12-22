import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import http from 'node:http'

const fixedTarget = process.env.SMARTGRADE_API_URL || ''
const discoveryEnabled = !fixedTarget && process.env.SMARTGRADE_DISCOVER_GATEWAY !== 'false'
const nacosAddress = (process.env.NACOS_ADDR || '127.0.0.1:8848').replace(/\/+$/, '')
const nacosUrl = nacosAddress.startsWith('http') ? nacosAddress : `http://${nacosAddress}`
const nacosNamespace = process.env.NACOS_NAMESPACE || 'public'
const nacosGroup = process.env.NACOS_GROUP || 'DEFAULT_GROUP'
const nacosUsername = process.env.NACOS_USERNAME || 'nacos'
const nacosPassword = process.env.NACOS_PASSWORD || '1111'

let accessToken = ''
let tokenExpiresAt = 0
let gatewayInstances = []
let lastAttemptAt = 0
let lastSuccessAt = 0
let refreshing = null
let roundRobin = 0

async function nacosLogin() {
  const body = new URLSearchParams({ username: nacosUsername, password: nacosPassword })
  const response = await fetch(`${nacosUrl}/nacos/v1/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body,
  })
  if (!response.ok) {
    accessToken = ''
    return
  }
  const payload = await response.json()
  accessToken = payload.accessToken || ''
  const ttl = Math.max(60, Number(payload.tokenTtl || 18000) - 60)
  tokenExpiresAt = Date.now() + ttl * 1000
}

function extractInstances(payload) {
  const data = payload?.data ?? payload
  const hosts = Array.isArray(data)
    ? data
    : (data?.hosts ?? data?.instances ?? data?.list ?? data?.pageItems)
  if (!Array.isArray(hosts)) return []
  return hosts
    .filter((item) => (item.ip || item.host) && Number(item.port) > 0)
    .filter((item) => item.healthy !== false && item.enabled !== false && Number(item.weight ?? 1) > 0)
    .map((item) => ({ ip: item.ip || item.host, port: Number(item.port) }))
}

async function queryGatewayInstances() {
  if (!accessToken || Date.now() >= tokenExpiresAt) {
    try {
      await nacosLogin()
    } catch {
      accessToken = ''
    }
  }
  const query = new URLSearchParams({
    serviceName: 'smartgrade-gateway',
    groupName: nacosGroup,
    namespaceId: nacosNamespace,
    healthyOnly: 'true',
  })
  const request = async (path) => {
    const headers = accessToken ? { Authorization: `Bearer ${accessToken}` } : {}
    return fetch(`${nacosUrl}${path}?${query}`, { headers })
  }
  let response = await request('/nacos/v3/admin/ns/instance/list')
  if (response.status === 401 || response.status === 403) {
    accessToken = ''
    try {
      await nacosLogin()
    } catch {
      return []
    }
    response = await request('/nacos/v3/admin/ns/instance/list')
  }
  if (response.status === 404) {
    response = await request('/nacos/v1/ns/instance/list')
  }
  if (!response.ok) {
    throw new Error(`Nacos 实例查询失败：HTTP ${response.status}`)
  }
  return extractInstances(await response.json())
}

async function refreshGateways() {
  const now = Date.now()
  if (now - lastAttemptAt < 1000) return gatewayInstances
  if (refreshing) return refreshing
  lastAttemptAt = now
  refreshing = (async () => {
    try {
      gatewayInstances = await queryGatewayInstances()
      lastSuccessAt = Date.now()
    } catch {
      // Nacos 短暂不可用时保留最近 15 秒的成功列表；实例被明确下线时列表会立即清空。
      if (Date.now() - lastSuccessAt > 15000) gatewayInstances = []
    } finally {
      refreshing = null
    }
    return gatewayInstances
  })()
  return refreshing
}

async function chooseGateway() {
  const instances = await refreshGateways()
  if (!instances.length) return null
  const selected = instances[roundRobin % instances.length]
  roundRobin += 1
  return `http://${selected.ip}:${selected.port}`
}

function gatewayUnavailable(response, message) {
  response.statusCode = 503
  response.setHeader('Content-Type', 'application/json; charset=utf-8')
  response.end(JSON.stringify({ code: 50301, message, data: null, traceId: null }))
}

function proxyToGateway(request, response, target) {
  const destination = new URL(target)
  const headers = { ...request.headers, host: destination.host }
  const proxyRequest = http.request({
    hostname: destination.hostname,
    port: destination.port || 80,
    path: request.url,
    method: request.method,
    headers,
  }, (proxyResponse) => {
    response.writeHead(proxyResponse.statusCode || 502, proxyResponse.headers)
    proxyResponse.pipe(response)
  })
  proxyRequest.on('error', () => {
    if (!response.headersSent) {
      gatewayUnavailable(response, '统一网关连接失败，请检查 Gateway 进程是否运行')
    } else {
      response.destroy()
    }
  })
  request.on('aborted', () => proxyRequest.destroy())
  request.pipe(proxyRequest)
}

const nacosGatewayDiscovery = {
  name: 'smartgrade-nacos-gateway-discovery',
  configureServer(server) {
    server.middlewares.use(async (request, response, next) => {
      if (!request.url?.startsWith('/api')) return next()
      try {
        const target = discoveryEnabled
          ? await chooseGateway()
          : (fixedTarget || 'http://127.0.0.1:8080')
        if (!target) {
          gatewayUnavailable(response, '统一网关当前不可用：Nacos 中没有在线实例，请稍后重试')
          return
        }
        proxyToGateway(request, response, target)
      } catch {
        gatewayUnavailable(response, '统一网关服务发现暂时不可用，请稍后重试')
      }
    })
  },
}

export default defineConfig({
  plugins: [vue(), nacosGatewayDiscovery],
})
