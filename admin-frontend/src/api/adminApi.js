import { httpAdminApi } from './httpAdminApi.js'
import { mockAdminApi } from './mockAdminApi.js'

const fullHttpMode = import.meta.env.VITE_ADMIN_API_MODE === 'http'
const categoryHttpMode = fullHttpMode || import.meta.env.VITE_ADMIN_CATEGORY_API_MODE === 'http'
const userHttpMode = fullHttpMode || import.meta.env.VITE_ADMIN_USER_API_MODE === 'http'
export const adminUserHttpMode = userHttpMode
const baseApi = fullHttpMode ? httpAdminApi : mockAdminApi

// Integrate M08-owned categories independently while other routes wait for
// the A/B/C/D service contracts to be implemented.
export const adminApi = {
  ...baseApi,
  getSummary: categoryHttpMode && !fullHttpMode
    ? async () => {
      const [summary, categories, users] = await Promise.all([
        mockAdminApi.getSummary(),
        httpAdminApi.listCategories(),
        userHttpMode ? httpAdminApi.listUsers() : mockAdminApi.listUsers(),
      ])
      return { ...summary, activeCategories: categories.filter((category) => category.enabled).length,
        restrictedUsers: users.filter((user) => user.status !== 'active').length }
    }
    : userHttpMode && !fullHttpMode
      ? async () => {
        const [summary, users] = await Promise.all([mockAdminApi.getSummary(), httpAdminApi.listUsers()])
        return { ...summary, restrictedUsers: users.filter((user) => user.status !== 'active').length }
      }
      : baseApi.getSummary,
  listCategories: categoryHttpMode ? httpAdminApi.listCategories : mockAdminApi.listCategories,
  saveCategory: categoryHttpMode ? httpAdminApi.saveCategory : mockAdminApi.saveCategory,
  setCategoryStatus: categoryHttpMode ? httpAdminApi.setCategoryStatus : mockAdminApi.setCategoryStatus,
  listUsers: userHttpMode ? httpAdminApi.listUsers : mockAdminApi.listUsers,
  setUserStatus: userHttpMode ? httpAdminApi.setUserStatus : mockAdminApi.setUserStatus,
  listAuditLogs: categoryHttpMode || userHttpMode ? httpAdminApi.listAuditLogs : baseApi.listAuditLogs,
}

export const adminApiMode = fullHttpMode
  ? 'http'
  : categoryHttpMode && userHttpMode
    ? 'category-user-http'
    : categoryHttpMode
    ? 'category-http'
    : userHttpMode
      ? 'user-http'
      : 'mock'
