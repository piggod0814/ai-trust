/**
 * 后端接口封装。
 *
 * 后端统一返回 {code, message, data}：
 *   code = 0    业务成功（注意：查证未命中也算成功，要看 data.found）
 *   code = 503  指纹服务或链不可用（外部依赖故障）
 *   code = 500  其他失败
 *
 * 所以不能只看 HTTP 状态码 —— 后端把业务错误也包在 200 里返回，
 * 必须解 code 才能分辨"没查到"和"服务挂了"。
 */

const BASE = '/api'

function unwrap(json) {
  if (!json || typeof json.code !== 'number') {
    throw new Error('后端返回格式异常')
  }
  if (json.code !== 0) {
    const err = new Error(json.message || `请求失败（code=${json.code}）`)
    err.code = json.code
    err.data = json.data
    throw err
  }
  return json.data
}

async function parse(res) {
  const text = await res.text()
  if (!text) {
    throw new Error(`空响应（HTTP ${res.status}）`)
  }
  try {
    return JSON.parse(text)
  } catch {
    throw new Error(`响应不是 JSON（HTTP ${res.status}）：${text.slice(0, 120)}`)
  }
}

export async function postForm(path, formData) {
  const res = await fetch(BASE + path, { method: 'POST', body: formData })
  return unwrap(await parse(res))
}

export async function get(path, params) {
  const qs = params ? '?' + new URLSearchParams(params).toString() : ''
  const res = await fetch(BASE + path + qs)
  return unwrap(await parse(res))
}

export const api = {
  health: () => get('/health'),
  upload: (file, aiModel, creator) => {
    const fd = new FormData()
    fd.append('file', file)
    fd.append('aiModel', aiModel || 'unknown')
    fd.append('creator', creator || 'unknown')
    return postForm('/evidence/upload', fd)
  },
  queryByFile: (file) => {
    const fd = new FormData()
    fd.append('file', file)
    return postForm('/evidence/query-by-file', fd)
  },
  similar: (file, topK = 5, minSimilarity = 0.85) => {
    const fd = new FormData()
    fd.append('file', file)
    fd.append('topK', topK)
    fd.append('minSimilarity', minSimilarity)
    return postForm('/evidence/similar', fd)
  },
  count: () => get('/evidence/count'),
  list: (page = 1, size = 10, filters = {}) => get('/evidence/list', { page, size, ...filters }),
  reconcile: () => get('/evidence/reconcile')
}

/** 链上时间戳是毫秒（FISCO 与以太坊不同，以太坊是秒） */
export function fmtTime(ts) {
  const n = Number(ts)
  if (!n || Number.isNaN(n)) return '—'
  return new Date(n).toLocaleString('zh-CN', { hour12: false })
}

export function short(hex, head = 10, tail = 6) {
  if (!hex) return '—'
  const s = String(hex)
  return s.length <= head + tail + 3 ? s : `${s.slice(0, head)}…${s.slice(-tail)}`
}
