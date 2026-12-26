import { http } from './m01/http.js'
import { notifyCreditChanged } from '../utils/creditRefresh.js'
const data = response => response.data.data
export const dClient = {
  submitReview: input => http.post('/reviews', input).then(data).then(review => {
    notifyCreditChanged(review.toUserId)
    return review
  }),
  reviews: (params, signal) => http.get('/reviews', { params, signal }).then(data),
  eligibility: orderId => http.get('/reviews/eligibility', { params: { orderId } }).then(data),
  submitReport: input => http.post('/reports', input).then(data),
  uploadReviewImage: file => {
    const body = new FormData(); body.append('file', file); body.append('usage', 'review')
    return http.post('/uploads', body).then(data)
  }
}
