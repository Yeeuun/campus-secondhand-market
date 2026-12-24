import { http } from './m01/http.js'

export const listNotifications = (params = {}) =>
  http.get('/notifications', { params }).then(response => response.data.data)
export const readNotification = id =>
  http.put(`/notifications/${id}/read`).then(response => response.data.data)
export const readAllNotifications = () =>
  http.put('/notifications/read-all').then(response => response.data.data)
