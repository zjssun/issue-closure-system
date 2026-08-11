const { API_BASE_URL } = require('./config')

const TOKEN_KEY = 'issue_rectification_access_token'
const USER_KEY = 'issue_rectification_current_user'

function request(options) {
  const { path, method = 'GET', data, suppressUnauthorizedRedirect = false } = options
  const token = wx.getStorageSync(TOKEN_KEY)
  const header = { 'content-type': 'application/json' }
  if (token) header.Authorization = `Bearer ${token}`

  return new Promise((resolve, reject) => {
    wx.request({
      url: `${API_BASE_URL}${path}`,
      method,
      data,
      header,
      timeout: 15000,
      success(response) {
        const body = response.data || {}
        if (response.statusCode >= 200 && response.statusCode < 300 && body.code === 'OK') {
          resolve(body.data)
          return
        }
        const error = {
          statusCode: response.statusCode,
          code: body.code || 'REQUEST_FAILED',
          message: body.message || '请求失败，请稍后重试',
        }
        if (response.statusCode === 401 && !suppressUnauthorizedRedirect) clearExpiredSession()
        reject(error)
      },
      fail() {
        reject({ statusCode: 0, code: 'NETWORK_ERROR', message: '网络不可用或服务暂时无法连接' })
      },
    })
  })
}

function clearExpiredSession() {
  wx.removeStorageSync(TOKEN_KEY)
  wx.removeStorageSync(USER_KEY)
  const pages = getCurrentPages()
  const current = pages[pages.length - 1]
  if (!current || current.route !== 'pages/login/index') {
    wx.reLaunch({ url: '/pages/login/index' })
  }
}

module.exports = { request, TOKEN_KEY, USER_KEY }
