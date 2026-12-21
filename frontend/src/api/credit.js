import { http } from './m01/http.js'
import '../credit.css'
import { notifyCreditChanged } from '../utils/creditRefresh.js'
const data = response => response.data.data
export const creditClient = {
 credit: (id, signal) => http.get(`/users/${encodeURIComponent(id)}/credit`, {signal}).then(data),
 creditLogs: (params, signal) => http.get('/users/me/credit-logs', {params,signal}).then(data),
 hideReview: (id,reason) => http.put(`/admin/reviews/${encodeURIComponent(id)}/hide`,{reason}).then(data).then(summary => {
   notifyCreditChanged(summary.userId)
   return summary
 })
}
