import { http } from './m01/http.js'

export const getBlocks = () => http.get('/blocks').then(response => response.data.data)
export const blockUser = blockedId => http.post('/blocks', { blockedId }).then(response => response.data.data)
export const unblockUser = blockedId => http.delete(`/blocks/${blockedId}`).then(response => response.data.data)
