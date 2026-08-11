const authApi = require('../../services/auth')
const authStore = require('../../stores/auth')

Page({
  data: { user: null, avatarText: '', loading: true },

  onShow() {
    this.restoreUser()
  },

  restoreUser() {
    this.setData({ loading: true })
    authStore.requireLogin().then((user) => {
      if (!user) return
      this.setData({
        user,
        avatarText: (user.displayName || user.username || '?').slice(0, 1),
      })
    }).catch((error) => {
      if (error.statusCode !== 401) wx.showToast({ title: error.message || '加载用户信息失败', icon: 'none' })
    }).finally(() => this.setData({ loading: false }))
  },

  showUnavailable() { wx.showToast({ title: '功能尚未开放', icon: 'none' }) },
  goSettings() { wx.navigateTo({ url: '/pages/settings/index' }) },

  logout() {
    wx.showModal({ title: '退出登录', content: '确认退出当前账号吗？', success: (result) => {
      if (!result.confirm) return
      authApi.logout().catch(() => {}).finally(() => {
        authStore.clearSession()
        wx.reLaunch({ url: '/pages/login/index' })
      })
    } })
  },
})
