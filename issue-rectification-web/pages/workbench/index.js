const authApi = require('../../services/auth')
const authStore = require('../../stores/auth')
const projectApi = require('../../services/project')
const acceptanceApi = require('../../services/acceptance')
const dashboardApi = require('../../services/dashboard')
const recentProjectStore = require('../../utils/recent-project')

Page({
  data: {
    user: null,
    avatarText: '',
    loading: true,
    recentProject: null,
    recentProjectLoading: false,
    canAccept: false,
    canDashboard: false,
  },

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
      this.loadRecentProject(user)
      this.loadAcceptanceAccess()
      this.loadDashboardAccess()
    }).catch((error) => {
      if (error.statusCode !== 401) wx.showToast({ title: error.message || '加载用户信息失败', icon: 'none' })
    }).finally(() => this.setData({ loading: false }))
  },

  loadAcceptanceAccess() {
    acceptanceApi.getOptions().then((options) => {
      this.setData({ canAccept: Boolean(options.managerProjects && options.managerProjects.length) })
    }).catch(() => this.setData({ canAccept: false }))
  },
  loadDashboardAccess() {
    dashboardApi.getOptions().then((options) => {
      this.setData({ canDashboard: Boolean(options.managerProjects && options.managerProjects.length) })
    }).catch(() => this.setData({ canDashboard: false }))
  },
  loadRecentProject(user) {
    const cachedProject = recentProjectStore.getRecentProject(user.id)
    if (!cachedProject) {
      this.loadNewestProject(user)
      return
    }
    this.setData({ recentProjectLoading: true })
    projectApi.getProject(cachedProject.id).then((project) => {
      const recentProject = recentProjectStore.saveRecentProject(project, user.id, cachedProject.accessedAt)
      this.setData({ recentProject: this.presentRecentProject(recentProject), recentProjectLoading: false })
    }).catch((error) => {
      if (error.statusCode === 403 || error.statusCode === 404) {
        recentProjectStore.removeRecentProject(user.id, cachedProject.id)
        this.loadNewestProject(user)
        return
      }
      this.setData({ recentProject: this.presentRecentProject(cachedProject), recentProjectLoading: false })
    })
  },

  loadNewestProject(user) {
    this.setData({ recentProjectLoading: true })
    projectApi.listProjects({ page: 1, pageSize: 1 }).then((response) => {
      const project = response.items && response.items.length ? response.items[0] : null
      const recentProject = project ? recentProjectStore.saveRecentProject(project, user.id) : null
      this.setData({ recentProject: recentProject ? this.presentRecentProject(recentProject) : null })
    }).catch(() => {
      this.setData({ recentProject: null })
    }).finally(() => this.setData({ recentProjectLoading: false }))
  },

  presentRecentProject(project) {
    const roleLabels = { MEMBER: '项目成员', RECTIFIER: '整改成员', MANAGER: '项目负责人' }
    const statusLabels = { ACTIVE: '进行中', INACTIVE: '已停用' }
    const managerNames = Array.isArray(project.managerNames) ? project.managerNames : []
    return Object.assign({}, project, {
      roleLabel: roleLabels[project.currentUserRole] || '项目成员',
      statusLabel: statusLabels[project.status] || project.status,
      managerText: managerNames.length ? managerNames.join('、') : '—',
      accessTimeText: recentProjectStore.formatAccessTime(project.accessedAt),
    })
  },

  openRecentProject() {
    const project = this.data.recentProject
    if (!project) return
    wx.navigateTo({ url: `/pages/project/detail/index?id=${project.id}` })
  },
  showUnavailable() { wx.showToast({ title: '功能尚未开放', icon: 'none' }) },
  goProjects() { wx.navigateTo({ url: '/pages/project/list/index' }) },
  goIssues() { wx.navigateTo({ url: '/pages/issue/list/index' }) },
  goRectifications() { wx.navigateTo({ url: '/pages/rectification/mine/index' }) },
  goAcceptances() { wx.navigateTo({ url: '/pages/acceptance/pending/index' }) },
  goDashboard() { wx.navigateTo({ url: '/pages/dashboard/index' }) },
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
