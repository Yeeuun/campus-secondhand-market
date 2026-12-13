import { http } from './m01/http.js'

const path = '/orders'
export const listOrders = (params) => http.get(path, { params }).then(r => r.data.data)
export const getOrder = (id) => http.get(`${path}/${encodeURIComponent(id)}`).then(r => r.data.data)
export const createOrder = (body) => http.post(path, body).then(r => r.data.data)
export const acceptOrder = (id) => http.put(`${path}/${encodeURIComponent(id)}/accept`).then(r => r.data.data)
export const rejectOrder = (id) => http.put(`${path}/${encodeURIComponent(id)}/reject`).then(r => r.data.data)
export const cancelOrder = (id) => http.put(`${path}/${encodeURIComponent(id)}/cancel`).then(r => r.data.data)
export const completeOrder = (id) => http.put(`${path}/${encodeURIComponent(id)}/complete`).then(r => r.data.data)
