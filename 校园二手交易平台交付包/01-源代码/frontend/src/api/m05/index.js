import { http } from '../m01/http.js'

export const conversations = params => http.get('/conversations', { params }).then(r => r.data.data)
export const createConversation = itemId => http.post('/conversations', { itemId }).then(r => r.data.data)
export const history = (id, params = {}) => http.get(`/conversations/${id}/messages`, { params }).then(r => r.data.data)
export const sendMessage = (id, content) => http.post(`/conversations/${id}/messages`, { content }).then(r => r.data.data)
export const markRead = (id, messageId) => http.post(`/conversations/${id}/read`, { messageId }).then(r => r.data.data)
