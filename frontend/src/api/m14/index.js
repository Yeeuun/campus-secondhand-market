import { http } from '../m01/http.js'

export const customerStatus = conversationId => http.get('/ai/customer-service/status', {
  params: conversationId ? { conversationId } : {}, silentSessionExpiry: true
}).then(response => response.data.data)
export const askCustomer = payload => http.post('/ai/customer-service', payload).then(response => response.data.data)
export const summarizeConversation = conversationId => http.post('/ai/session-summary', { conversationId }).then(response => response.data.data)
