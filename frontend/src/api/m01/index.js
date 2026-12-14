import { http } from './http.js'

export { ensureCsrf, refreshCsrf } from './http.js'
export async function sendCode(email) { return (await http.post('/auth/code', { email })).data.data }
export async function login(email, code) { return (await http.post('/auth/login', { email, code })).data.data }
export async function logout() { await http.post('/auth/logout') }
export async function getMe(options = {}) {
  return (await http.get('/users/me', { silentSessionExpiry: options.silent })).data.data
}
export async function patchMe(fields) { return (await http.patch('/users/me', fields)).data.data }
export async function getPublicProfile(id) { return (await http.get(`/users/${id}/profile`)).data.data }
export async function uploadAvatar(file) {
  const form = new FormData()
  form.append('file', file)
  form.append('usage', 'avatar')
  return (await http.post('/uploads', form)).data.data
}
