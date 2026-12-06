const BASE = '/api/todos'

async function request(url, options) {
  const res = await fetch(url, options)
  if (res.status === 204) {
    return null
  }
  const body = await res.json().catch(() => null)
  if (!res.ok) {
    let message = body && body.message ? body.message : `请求失败（${res.status}）`
    if (body && body.fieldErrors) {
      const details = Object.values(body.fieldErrors).join('；')
      if (details) {
        message = details
      }
    }
    throw new Error(message)
  }
  return body
}

export function listTodos({ done, keyword, page = 0, size = 20 } = {}) {
  const params = new URLSearchParams()
  if (done !== undefined && done !== null) {
    params.set('done', String(done))
  }
  if (keyword) {
    params.set('keyword', keyword)
  }
  params.set('page', String(page))
  params.set('size', String(size))
  return request(`${BASE}?${params.toString()}`)
}

export function createTodo(payload) {
  return request(BASE, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload)
  })
}

export function toggleTodo(id) {
  return request(`${BASE}/${id}/toggle`, { method: 'PATCH' })
}

export function updateTodo(id, payload) {
  return request(`${BASE}/${id}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload)
  })
}

export function deleteTodo(id) {
  return request(`${BASE}/${id}`, { method: 'DELETE' })
}
