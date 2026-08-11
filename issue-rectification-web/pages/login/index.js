const authApi = require('../../services/auth')
const authStore = require('../../stores/auth')

Page({
  data: {
    identifier: '',
    password: '',
    loading: false,
    registrationEnabled: false,
    configLoaded: false,
  },

  onLoad(options) {
    if (options.identifier) this.setData({ identifier: options.identifier })
    this.loadConfig()
  },

  onShow() {
    if (authStore.getToken()) {
      authStore.refreshCurrentUser().then((user) => {
        if (user) wx.reLaunch({ url: '/pages/workbench/index' })
      }).catch(() => {})
    }
  },

  loadConfig() {
    authStore.loadPublicConfig().then((config) => {
      this.setData({ registrationEnabled: config.registrationEnabled, configLoaded: true })
    }).catch(() => this.setData({ configLoaded: true }))
  },

  onIdentifierInput(event) { this.setData({ identifier: event.detail.value }) },
  onPasswordInput(event) { this.setData({ password: event.detail.value }) },

  submitLogin() {
    const identifier = this.data.identifier.trim()
    const password = this.data.password
    if (!identifier || !password) return wx.showToast({ title: '请输入账号和密码', icon: 'none' })
    this.setData({ loading: true })
    authApi.login(identifier, password).then((result) => {
      authStore.setSession(result.accessToken, result.user)
      wx.reLaunch({ url: '/pages/workbench/index' })
    }).catch((error) => {
      this.setData({ password: '' })
      wx.showToast({ title: error.message || '账号、邮箱或密码不正确', icon: 'none' })
    }).finally(() => this.setData({ loading: false }))
  },

  goRegister() {
    if (!this.data.registrationEnabled) return
    wx.navigateTo({ url: '/pages/register/index' })
  },
})
