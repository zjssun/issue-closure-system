const projectApi = require('../../../services/project')
const authStore = require('../../../stores/auth')
const recentProjectStore = require('../../../utils/recent-project')

const ROLE_LABELS = { MEMBER: '项目成员', RECTIFIER: '整改成员', MANAGER: '项目负责人' }
const STATUS_LABELS = { ACTIVE: '进行中', INACTIVE: '已停用' }

Page({
  data: {
    projectId: null,
    project: null,
    members: [],
    loading: true,
    failed: false,
    candidateKeyword: '',
    candidates: [],
    candidateLoading: false,
    candidateFailed: false,
    candidateSearched: false,
    rolePanelVisible: false,
    selectedMember: null,
    changingRole: false,
    deleting: false,
  },

  onLoad(options) {
    const projectId = Number(options.id)
    if (!Number.isInteger(projectId) || projectId <= 0) {
      wx.showToast({ title: '项目参数不正确', icon: 'none' })
      this.goBack()
      return
    }
    this.setData({ projectId })
  },

  onShow() {
    if (this.data.projectId) this.loadData()
  },

  onPullDownRefresh() {
    this.loadData().finally(() => wx.stopPullDownRefresh())
  },

  goBack() {
    if (getCurrentPages().length > 1) {
      wx.navigateBack({ delta: 1 })
      return
    }
    wx.reLaunch({ url: '/pages/project/list/index' })
  },

  retry() {
    this.loadData()
  },

  loadData() {
    this.setData({ loading: true, failed: false })
    const { projectId } = this.data
    return Promise.all([projectApi.getProject(projectId), projectApi.listMembers(projectId)])
      .then(([project, members]) => {
        const presentedProject = this.presentProject(project)
        this.setData({ project: presentedProject, members: members.map((item) => this.presentMember(item)), failed: false })
        const user = authStore.getUser()
        if (user) recentProjectStore.saveRecentProject(project, user.id)
      }).catch((error) => {
        this.setData({ failed: true })
        wx.showToast({ title: error.message || '项目加载失败', icon: 'none' })
      }).finally(() => this.setData({ loading: false }))
  },

  presentProject(project) {
    return Object.assign({}, project, {
      statusLabel: STATUS_LABELS[project.status] || project.status,
      roleLabel: ROLE_LABELS[project.currentUserRole] || '项目成员',
      managerText: project.managerNames && project.managerNames.length ? project.managerNames.join('、') : '—',
      canCreateIssue: project.status === 'ACTIVE' && (project.currentUserRole === 'MEMBER' || project.currentUserRole === 'MANAGER'),
    })
  },

  presentMember(member) {
    const joinedAt = member.joinedAt ? member.joinedAt.replace('T', ' ').slice(0, 16) : '—'
    const displayName = member.displayName || member.username || '成员'
    return Object.assign({}, member, {
      avatarText: displayName.slice(0, 1),
      joinedAtText: joinedAt,
      roleLabel: ROLE_LABELS[member.projectRole] || member.projectRole,
    })
  },

  showUnavailable() {
    wx.showToast({ title: '功能尚未开放', icon: 'none' })
  },

  goProjectIssues() {
    wx.navigateTo({ url: `/pages/issue/list/index?projectId=${this.data.projectId}` })
  },

  goDashboard() {
    if (!this.data.project || this.data.project.currentUserRole !== 'MANAGER') return
    wx.navigateTo({ url: `/pages/dashboard/index?projectId=${this.data.projectId}` })
  },

  createProjectIssue() {
    if (!this.data.project || !this.data.project.canCreateIssue) {
      wx.showToast({ title: '当前项目状态或角色不能登记问题', icon: 'none' })
      return
    }
    wx.navigateTo({ url: `/pages/issue/create/index?projectId=${this.data.projectId}` })
  },

  onCandidateInput(event) {
    this.setData({ candidateKeyword: event.detail.value, candidates: [], candidateSearched: false, candidateFailed: false })
  },

  searchCandidate() {
    const identifier = this.data.candidateKeyword.trim()
    if (!identifier) return wx.showToast({ title: '请输入完整账号或邮箱', icon: 'none' })
    this.setData({ candidateLoading: true, candidateFailed: false, candidateSearched: true })
    projectApi.findMemberCandidates(this.data.projectId, identifier).then((candidates) => {
      this.setData({ candidates })
    }).catch((error) => {
      this.setData({ candidateFailed: true })
      wx.showToast({ title: error.message || '查找邀请对象失败', icon: 'none' })
    }).finally(() => this.setData({ candidateLoading: false }))
  },

  retryCandidate() {
    this.searchCandidate()
  },

  addCandidate(event) {
    const userId = event.currentTarget.dataset.userId
    wx.showModal({
      title: '邀请用户加入项目',
      content: '邀请后该用户将直接加入项目，默认成为项目成员，可随后调整角色。',
      success: (result) => {
        if (!result.confirm) return
        projectApi.addMember(this.data.projectId, userId).then(() => {
          this.setData({ candidateKeyword: '', candidates: [], candidateSearched: false })
          wx.showToast({ title: '添加成功', icon: 'success' })
          this.loadData()
        }).catch((error) => wx.showToast({ title: error.message || '邀请成员失败', icon: 'none' }))
      },
    })
  },

  openRolePanel(event) {
    this.setData({ selectedMember: event.currentTarget.dataset.member, rolePanelVisible: true })
  },

  closeRolePanel() {
    if (!this.data.changingRole) this.setData({ rolePanelVisible: false, selectedMember: null })
  },

  preventClose() {},

  changeRole(event) {
    const projectRole = event.currentTarget.dataset.role
    const member = this.data.selectedMember
    if (!member || member.projectRole === projectRole || this.data.changingRole) return
    this.setData({ changingRole: true })
    projectApi.updateMemberRole(this.data.projectId, member.userId, projectRole).then(() => {
      this.setData({ rolePanelVisible: false, selectedMember: null })
      wx.showToast({ title: '项目角色已更新', icon: 'success' })
      this.loadData()
    }).catch((error) => wx.showToast({ title: error.message || '角色调整失败', icon: 'none' }))
      .finally(() => this.setData({ changingRole: false }))
  },

  confirmDeleteProject() {
    const project = this.data.project
    if (!project || !project.canEdit || this.data.deleting) return
    wx.showModal({
      title: '删除项目',
      content: `确认删除“${project.name}”吗？删除后项目将不再显示在项目列表中。`,
      confirmText: '删除',
      confirmColor: '#dc2626',
      success: (result) => {
        if (!result.confirm) return
        this.setData({ deleting: true })
        projectApi.deleteProject(this.data.projectId).then(() => {
          const user = authStore.getUser()
          if (user) recentProjectStore.removeRecentProject(user.id, this.data.projectId)
          wx.showToast({ title: '项目已删除', icon: 'success' })
          wx.reLaunch({ url: '/pages/project/list/index' })
        }).catch((error) => {
          wx.showToast({ title: error.message || '删除项目失败', icon: 'none' })
        }).finally(() => this.setData({ deleting: false }))
      },
    })
  },

  confirmRemove(event) {
    const member = event.currentTarget.dataset.member
    wx.showModal({
      title: '移除项目成员',
      content: `确认移除“${member.displayName}”吗？`,
      confirmColor: '#dc2626',
      success: (result) => {
        if (!result.confirm) return
        projectApi.removeMember(this.data.projectId, member.userId).then(() => {
          wx.showToast({ title: '成员已移除', icon: 'success' })
          this.loadData()
        }).catch((error) => wx.showToast({ title: error.message || '移除成员失败', icon: 'none' }))
      },
    })
  },
})
