import axios from 'axios';

/**
 * Axios client for the SpendWise API.
 * - Auth tokens live in HttpOnly cookies (JS never sees them).
 * - State-changing requests echo the CSRF cookie in X-CSRF-Token.
 * - A 401 triggers one silent refresh and a retry; if that fails the app logs out.
 */
export const api = axios.create({
  baseURL: `${import.meta.env.VITE_API_URL || ''}/api`,
  withCredentials: true,
  timeout: 60000,
});

const UNSAFE = new Set(['post', 'put', 'patch', 'delete']);

function readCookie(name) {
  const m = document.cookie.match(new RegExp(`(?:^|; )${name}=([^;]*)`));
  return m ? decodeURIComponent(m[1]) : null;
}

let csrfPromise = null;
async function ensureCsrf() {
  const existing = readCookie('sw_csrf');
  if (existing) return existing;
  csrfPromise ||= axios
    .get(`${api.defaults.baseURL}/auth/csrf`, { withCredentials: true })
    .then((r) => r.data.data.csrfToken)
    .finally(() => {
      csrfPromise = null;
    });
  return csrfPromise;
}

api.interceptors.request.use(async (config) => {
  if (UNSAFE.has((config.method || 'get').toLowerCase())) {
    config.headers['X-CSRF-Token'] = await ensureCsrf();
  }
  return config;
});

let refreshPromise = null;
const NO_REFRESH = ['/auth/login', '/auth/register', '/auth/refresh', '/auth/logout'];

api.interceptors.response.use(
  (res) => res,
  async (error) => {
    const { config, response } = error;
    if (!response || !config) return Promise.reject(error);

    // CSRF cookie missing/rotated: fetch a fresh one and retry once.
    if (response.status === 403 && response.data?.error?.code === 'CSRF_INVALID' && !config._csrfRetry) {
      config._csrfRetry = true;
      document.cookie = 'sw_csrf=; Max-Age=0; path=/';
      config.headers['X-CSRF-Token'] = await ensureCsrf();
      return api(config);
    }

    if (response.status === 401 && !config._retry && !NO_REFRESH.some((p) => config.url?.startsWith(p))) {
      config._retry = true;
      try {
        refreshPromise ||= api.post('/auth/refresh').finally(() => {
          refreshPromise = null;
        });
        await refreshPromise;
        return api(config);
      } catch (refreshErr) {
        window.dispatchEvent(new Event('auth:expired'));
        return Promise.reject(refreshErr);
      }
    }
    return Promise.reject(error);
  }
);

/** Turn any API error into a readable message plus per-field errors. */
export function parseError(err) {
  const e = err?.response?.data?.error;
  if (e) {
    const fields = {};
    for (const d of e.details || []) if (d.field && !fields[d.field]) fields[d.field] = d.message;
    return { message: e.message, fields, code: e.code, status: err.response.status };
  }
  if (err?.code === 'ECONNABORTED') return { message: 'The request timed out. Please try again.', fields: {} };
  if (err?.request && !err.response) return { message: 'Cannot reach the server. Is the API running?', fields: {} };
  return { message: err?.message || 'Something went wrong', fields: {} };
}

const unwrap = (p) => p.then((r) => r.data);

export const authApi = {
  me: () => unwrap(api.get('/auth/me')),
  login: (body) => unwrap(api.post('/auth/login', body)),
  register: (body) => unwrap(api.post('/auth/register', body)),
  logout: () => unwrap(api.post('/auth/logout')),
  updateProfile: (body) => unwrap(api.put('/auth/profile', body)),
  changePassword: (body) => unwrap(api.put('/auth/change-password', body)),
  completeOnboarding: (body) => unwrap(api.put('/auth/onboarding', body)),
};

export const progressApi = {
  get: () => unwrap(api.get('/progress')),
};

export const transactionsApi = {
  list: (params) => unwrap(api.get('/transactions', { params })),
  get: (id) => unwrap(api.get(`/transactions/${id}`)),
  create: (body) => unwrap(api.post('/transactions', body)),
  update: (id, body) => unwrap(api.put(`/transactions/${id}`, body)),
  remove: (id) => unwrap(api.delete(`/transactions/${id}`)),
  attachReceipt: (id, file) => {
    const fd = new FormData();
    fd.append('receipt', file);
    return unwrap(api.post(`/transactions/${id}/receipt`, fd));
  },
  categories: () => unwrap(api.get('/transactions/categories')),
  createCategory: (body) => unwrap(api.post('/transactions/categories', body)),
  deleteCategory: (id) => unwrap(api.delete(`/transactions/categories/${id}`)),
};

export const dashboardApi = {
  summary: (params) => unwrap(api.get('/dashboard/summary', { params })),
  charts: (params) => unwrap(api.get('/dashboard/charts', { params })),
  recent: (params) => unwrap(api.get('/dashboard/recent-transactions', { params })),
  upcoming: (params) => unwrap(api.get('/dashboard/upcoming', { params })),
};

export const budgetsApi = {
  list: (params) => unwrap(api.get('/budgets', { params })),
  create: (body) => unwrap(api.post('/budgets', body)),
  update: (id, body) => unwrap(api.put(`/budgets/${id}`, body)),
  remove: (id) => unwrap(api.delete(`/budgets/${id}`)),
  copyPrevious: (body) => unwrap(api.post('/budgets/copy-previous', body)),
};

export const subscriptionsApi = {
  list: (params) => unwrap(api.get('/subscriptions', { params })),
  create: (body) => unwrap(api.post('/subscriptions', body)),
  update: (id, body) => unwrap(api.put(`/subscriptions/${id}`, body)),
  remove: (id) => unwrap(api.delete(`/subscriptions/${id}`)),
  markPaid: (id) => unwrap(api.post(`/subscriptions/${id}/mark-paid`)),
};

export const goalsApi = {
  list: () => unwrap(api.get('/goals')),
  create: (body) => unwrap(api.post('/goals', body)),
  update: (id, body) => unwrap(api.put(`/goals/${id}`, body)),
  remove: (id) => unwrap(api.delete(`/goals/${id}`)),
  contribute: (id, body) => unwrap(api.post(`/goals/${id}/contributions`, body)),
};

export const aiApi = {
  chat: (body) => unwrap(api.post('/ai/chat', body)),
  insights: () => unwrap(api.get('/ai/insights')),
  review: (params) => unwrap(api.get('/ai/review', { params })),
};

export const receiptsApi = {
  /** text and confidence come from services/ocr.js, which reads the photo in the browser. */
  scan: (file, { text, confidence }) => {
    const fd = new FormData();
    fd.append('receipt', file);
    fd.append('text', text);
    if (confidence != null) fd.append('confidence', confidence);
    return unwrap(api.post('/receipts/scan', fd, { timeout: 120000 }));
  },
  get: (id) => unwrap(api.get(`/receipts/${id}`)),
  confirm: (id, body) => unwrap(api.post(`/receipts/${id}/confirm`, body)),
  remove: (id) => unwrap(api.delete(`/receipts/${id}`)),
};

export const statementsApi = {
  check: (rows) => unwrap(api.post('/statements/check', { rows })),
  save: (rows) => unwrap(api.post('/statements/import', { rows })),
};

export const liveApi = {
  status: () => unwrap(api.get('/live')),
  connect: () => unwrap(api.post('/live/link')),
  disconnect: () => unwrap(api.delete('/live/link')),
};

export const reportsApi = {
  summary: (params) => unwrap(api.get('/reports/summary', { params })),
  monthly: (params) => unwrap(api.get('/reports/monthly', { params })),
  categories: (params) => unwrap(api.get('/reports/categories', { params })),
  exportCsv: (params) => api.get('/reports/export', { params, responseType: 'blob' }),
};

export const notificationsApi = {
  list: (params) => unwrap(api.get('/notifications', { params })),
  markRead: (id) => unwrap(api.patch(`/notifications/${id}/read`)),
  markAllRead: () => unwrap(api.patch('/notifications/read-all')),
  remove: (id) => unwrap(api.delete(`/notifications/${id}`)),
};

/** Fetch a protected image (cookie-authenticated) and return an object URL. */
export async function fetchImageUrl(path) {
  const res = await api.get(path.replace(/^\/api/, ''), { responseType: 'blob' });
  return URL.createObjectURL(res.data);
}
