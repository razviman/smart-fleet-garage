// Small fetch wrapper used by every page.
// - adds the JWT from localStorage as "Authorization: Bearer ..."
// - turns error responses into thrown Errors with a readable message

const TOKEN_KEY = 'sfg-token'

export const getToken = () => localStorage.getItem(TOKEN_KEY)
export const setToken = (token) => localStorage.setItem(TOKEN_KEY, token)
export const clearToken = () => localStorage.removeItem(TOKEN_KEY)

// the JWT payload is base64-encoded JSON; "sub" holds the user's email
export function currentUserEmail() {
  const token = getToken()
  if (!token) return null
  try {
    return JSON.parse(atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/'))).sub
  } catch {
    return null
  }
}

let onUnauthorized = () => {}
export const setUnauthorizedHandler = (fn) => { onUnauthorized = fn }

export async function api(path, { method = 'GET', body, auth = true, headers: extraHeaders = {} } = {}) {
  const headers = { ...extraHeaders }
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  if (auth && getToken()) headers.Authorization = `Bearer ${getToken()}`

  const res = await fetch(path, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  })

  // an expired or invalid token: fleet-service answers 401/403, so send the user back to login
  if (auth && (res.status === 401 || res.status === 403)) {
    onUnauthorized()
    throw new Error('Your session has expired, please log in again.')
  }

  const text = await res.text()
  let data = text
  try { data = text ? JSON.parse(text) : null } catch { /* plain text answer, e.g. from the chat */ }

  if (!res.ok) {
    const message = (data && data.message) || (data && data.error) || `Request failed (${res.status})`
    throw new Error(message)
  }
  return data
}
