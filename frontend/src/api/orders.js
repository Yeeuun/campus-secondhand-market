import http from './http.js'

const path = '/orders'
export const listOrders = (params) => http.get(path, { params })
export const createOrder = (body) => http.post(path, body)
export const acceptOrder = (id) => http.put(`${path}/${encodeURIComponent(id)}/accept`)
export const rejectOrder = (id) => http.put(`${path}/${encodeURIComponent(id)}/reject`)
export const cancelOrder = (id) => http.put(`${path}/${encodeURIComponent(id)}/cancel`)
export const completeOrder = (id) => http.put(`${path}/${encodeURIComponent(id)}/complete`)
