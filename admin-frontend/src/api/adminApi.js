import { httpAdminApi } from './httpAdminApi.js'
import { mockAdminApi } from './mockAdminApi.js'

const fullHttpMode = import.meta.env.VITE_ADMIN_API_MODE === 'http'
const categoryHttpMode = fullHttpMode || import.meta.env.VITE_ADMIN_CATEGORY_API_MODE === 'http'
const baseApi = fullHttpMode ? httpAdminApi : mockAdminApi

// Integrate M08-owned categories independently while other routes wait for
// the A/B/C/D service contracts to be implemented.
export const adminApi = {
  ...baseApi,
  getSummary: categoryHttpMode && !fullHttpMode
    ? async () => {
      const [summary, categories] = await Promise.all([
        mockAdminApi.getSummary(),
        httpAdminApi.listCategories(),
      ])
      return { ...summary, activeCategories: categories.filter((category) => category.enabled).length }
    }
    : baseApi.getSummary,
  listCategories: categoryHttpMode ? httpAdminApi.listCategories : mockAdminApi.listCategories,
  saveCategory: categoryHttpMode ? httpAdminApi.saveCategory : mockAdminApi.saveCategory,
  setCategoryStatus: categoryHttpMode ? httpAdminApi.setCategoryStatus : mockAdminApi.setCategoryStatus,
  listAuditLogs: categoryHttpMode ? httpAdminApi.listAuditLogs : baseApi.listAuditLogs,
}

export const adminApiMode = fullHttpMode
  ? 'http'
  : categoryHttpMode
    ? 'category-http'
    : 'mock'
