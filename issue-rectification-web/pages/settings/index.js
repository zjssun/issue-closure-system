const authApi = require('../../services/auth')
const authStore = require('../../stores/auth')
const userApi = require('../../services/user')

Page({
  data: {
    user: null,
    displayName: '',
    currentPassword: '',
    newPassword: '',
    confirmPassword: '',
    loading: true,
    savingProfile: false,
    savingPassword: false,
  },

  onShow() {
    this.loadCurrentUser()
  },

  onPullDownRefresh() {
    this.loadCurrentUser().finally(() => wx.stopPullDownRefresh())
  },

  loadCurrentUser() {
    this.setData({ loading: true })
    return authStore.requireLogin().then((user) => {
      if (!user) return null
      this.setData({ user, displayName: user.displayName || '' })
      return user
    }).catch((error) => {
      if (error.statusCode !== 401) wx.showToast({ title: error.message || '加载账号信息失败', icon: 'none' })
      throw error
    }).finally(() => this.setData({ loading: false }))
  },

  goBack() {
    if (getCurrentPages().length > 1) {
      wx.navigateBack({ delta: 1 })
      return
    }
    wx.reLaunch({ url: '/pages/workbench/index' })
  },
  logout() {
    wx.showModal({ title: '退出登录', content: '确认退出当前账号吗？', success: (result) => {
      if (!result.confirm) return
      authApi.logout().catch(() => {}).finally(() => {
        authStore.clearSession()
        wx.reLaunch({ url: '/pages/login/index' })
      })
    } })
  },
  onProfileInput(event) {
    this.setData({ displayName: event.detail.value })
  },

  onPasswordInput(event) {
    this.setData({ [event.currentTarget.dataset.field]: event.detail.value })
  },

  saveProfile() {
    const displayName = this.data.displayName.trim()
    if (!displayName) return wx.showToast({ title: '请输入姓名', icon: 'none' })
    if (this.data.savingProfile) return
    this.setData({ savingProfile: true })
    userApi.updateMyProfile({ displayName }).then((user) => {
      authStore.setUser(user)
      this.setData({ user, displayName: user.displayName })
      wx.showToast({ title: '姓名已保存', icon: 'success' })
    }).catch((error) => {
      wx.showToast({ title: error.message || '保存失败', icon: 'none' })
    }).finally(() => this.setData({ savingProfile: false }))
  },

  changePassword() {
    const { currentPassword, newPassword, confirmPassword } = this.data
    if (!currentPassword || !newPassword || !confirmPassword) return wx.showToast({ title: '请完整填写密码信息', icon: 'none' })
    if (newPassword !== confirmPassword) return wx.showToast({ title: '两次输入的新密码不一致', icon: 'none' })
    if (this.data.savingPassword) return
    this.setData({ savingPassword: true })
    userApi.changeMyPassword({ currentPassword, newPassword, confirmPassword }).then(() => {
      this.setData({ currentPassword: '', newPassword: '', confirmPassword: '' })
      wx.showToast({ title: '密码已修改', icon: 'success' })
    }).catch((error) => {
      wx.showToast({ title: error.message || '修改密码失败', icon: 'none' })
    }).finally(() => this.setData({ savingPassword: false }))
  },
})
