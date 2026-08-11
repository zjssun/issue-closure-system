const authApi = require('../../services/auth')
const authStore = require('../../stores/auth')

Page({
  data: {
    username: '',
    displayName: '',
    email: '',
    emailCode: '',
    password: '',
    confirmPassword: '',
    sendingCode: false,
    registering: false,
    secondsRemaining: 0,
    registrationEnabled: false,
  },

  onLoad() {
    authStore.loadPublicConfig().then((config) => {
      this.setData({ registrationEnabled: config.registrationEnabled })
      if (!config.registrationEnabled) {
        wx.showToast({ title: '当前未开放用户注册', icon: 'none' })
      }
    }).catch(() => {})
  },

  onUnload() { this.clearCountdown() },
  onFieldInput(event) { this.setData({ [event.currentTarget.dataset.field]: event.detail.value }) },

  sendEmailCode() {
    const email = this.data.email.trim()
    if (!this.data.registrationEnabled) return wx.showToast({ title: '当前未开放用户注册', icon: 'none' })
    if (!/^\S+@\S+\.\S+$/.test(email)) return wx.showToast({ title: '请输入有效邮箱地址', icon: 'none' })
    if (this.data.sendingCode || this.data.secondsRemaining > 0) return
    this.setData({ sendingCode: true })
    authApi.sendEmailCode(email).then(() => {
      wx.showToast({ title: '验证码已发送', icon: 'success' })
      this.startCountdown()
    }).catch((error) => {
      wx.showToast({ title: error.statusCode === 429 ? '操作频繁，请稍后重试' : error.message, icon: 'none' })
    }).finally(() => this.setData({ sendingCode: false }))
  },

  startCountdown() {
    this.clearCountdown()
    this.setData({ secondsRemaining: 60 })
    this.timer = setInterval(() => {
      const next = this.data.secondsRemaining - 1
      if (next <= 0) {
        this.clearCountdown()
        this.setData({ secondsRemaining: 0 })
      } else this.setData({ secondsRemaining: next })
    }, 1000)
  },

  clearCountdown() {
    if (this.timer) {
      clearInterval(this.timer)
      this.timer = null
    }
  },

  submitRegister() {
    const data = {
      username: this.data.username.trim(),
      displayName: this.data.displayName.trim(),
      email: this.data.email.trim(),
      emailCode: this.data.emailCode.trim(),
      password: this.data.password,
      confirmPassword: this.data.confirmPassword,
    }
    if (!data.username || !data.displayName || !data.email || !data.emailCode || !data.password || !data.confirmPassword) return wx.showToast({ title: '请完整填写注册信息', icon: 'none' })
    if (data.password !== data.confirmPassword) return wx.showToast({ title: '两次输入的密码不一致', icon: 'none' })
    if (this.data.registering) return
    this.setData({ registering: true })
    authApi.register(data).then(() => {
      wx.showToast({ title: '注册成功，请登录', icon: 'success' })
      setTimeout(() => wx.redirectTo({ url: `/pages/login/index?identifier=${encodeURIComponent(data.username)}` }), 500)
    }).catch((error) => {
      if (error.code === 'EMAIL_CODE_INVALID' || error.code === 'EMAIL_CODE_EXPIRED') this.setData({ emailCode: '' })
      wx.showToast({ title: error.statusCode === 429 ? '操作频繁，请稍后重试' : error.message, icon: 'none' })
    }).finally(() => this.setData({ registering: false }))
  },

  backToLogin() { wx.navigateBack() },
})
