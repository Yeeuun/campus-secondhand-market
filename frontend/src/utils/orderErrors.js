export function orderErrorMessage(error) {
  if (error?.code === 'ACCOUNT_BANNED' || error?.code === 'CSRF_INVALID') return error.message
  switch (error?.status) {
    case 400: return error.message || '订单参数不合法，请检查后重试'
    case 401: return '登录状态已失效，请先登录'
    case 403: return error.code === 'SELF_PURCHASE_FORBIDDEN' ? '不能购买自己的商品' : '当前账号无权执行此操作'
    case 404: return error.message || '商品或订单不存在'
    case 409:
      if (error.code === 'ORDER_CONVERSATION_REQUIRED') return '请先点击咨询卖家，沟通约定时间地点后再下单。'
      return error.code === 'ORDER_DUPLICATE_PENDING' ? '你已对该商品提交待确认申请' : '商品或订单状态已变化，请刷新后重试'
    case 503: return '订单服务尚未接入，请稍后再试'
    default: return error?.message || '网络连接失败，请稍后重试'
  }
}
