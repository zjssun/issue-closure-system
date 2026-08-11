const authApi = require('../services/auth')
const { TOKEN_KEY, USER_KEY } = require('../utils/request')

const state = { token: '', user: null, publicConfig: null }

function hydrate() {
  state.token = wx.getStorageSync(TOKEN_KEY) || ''
  state.user = wx.getStorageSync(USER_KEY) || null
  return state.user
}
function getToken() { return state.token || wx.getStorageSync(TOKEN_KEY) || '' }
function getUser() { return state.user || wx.getStorageSync(USER_KEY) || null }
function getPublicConfig() { return state.publicConfig }
function setSession(accessToken, user) {
  state.token = accessToken
  state.user = user
  wx.setStorageSync(TOKEN_KEY, accessToken)
  wx.setStorageSync(USER_KEY, user)
}
function setUser(user) {
  state.user = user
  wx.setStorageSync(USER_KEY, user)
}
function clearSession() {
  state.token = ''
  state.user = null
  wx.removeStorageSync(TOKEN_KEY)
  wx.removeStorageSync(USER_KEY)
}
function loadPublicConfig() {
  return authApi.publicConfig().then((config) => {
    state.publicConfig = config
    return config
  })
}
function refreshCurrentUser() {
  if (!getToken()) return Promise.resolve(null)
  return authApi.me().then((user) => {
    setUser(user)
    return user
  }).catch((error) => {
    if (error.statusCode === 401) clearSession()
    throw error
  })
}
function requireLogin() {
  if (!getToken()) {
    wx.reLaunch({ url: '/pages/login/index' })
    return Promise.resolve(null)
  }
  return refreshCurrentUser()
}

module.exports = { hydrate, getToken, getUser, getPublicConfig, setSession, setUser, clearSession, loadPublicConfig, refreshCurrentUser, requireLogin }
