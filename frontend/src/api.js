export class ApiError extends Error {
  constructor(status) {
    super('HTTP ' + status)
    this.status = status
  }
}

async function request(path, options = {}) {
  const response = await fetch('/api/v1' + path, {
    credentials: 'same-origin', cache: 'no-store', ...options
  })
  if (!response.ok) throw new ApiError(response.status)
  return response.status === 204 ? null : response.json()
}

async function post(path, body) {
  const csrf = await request('/csrf')
  return request(path, { method: 'POST', body,
    headers: { [csrf.headerName]: csrf.token } })
}

export const api = {
  me: () => request('/me'),
  login: (login, senha) => post('/login', new URLSearchParams({ username: login, password: senha })),
  logout: () => post('/logout'),
  produtos: (q, signal) => request('/produtos?' + new URLSearchParams({ q }), { signal })
}
