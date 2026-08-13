const projectApi = require('../../../services/project')
const authStore = require('../../../stores/auth')
const recentProjectStore = require('../../../utils/recent-project')

const PAGE_SIZE = 10

Page({
  data: {
    keyword: '',
    projects: [],
    page: 1,
    pageSize: PAGE_SIZE,
    total: 0,
    loading: true,
    loadingMore: false,
    failed: false,
    hasMore: false,
    formVisible: false,
    formMode: 'create',
    formId: null,
    formName: '',
    formCode: '',
    formDescription: '',
    formStatus: 'ACTIVE',
    submitting: false,
    refreshOnShow: false,
  },

  onShow() {
    if (this.data.loading || this.data.projects.length === 0 || this.data.refreshOnShow) {
      this.setData({ refreshOnShow: false })
      this.loadProjects(true)
    }
  },

  onPullDownRefresh() {
    this.loadProjects(true).finally(() => wx.stopPullDownRefresh())
  },

  onReachBottom() {
    if (this.data.hasMore && !this.data.loadingMore && !this.data.loading) this.loadProjects(false)
  },

  goBack() {
    if (getCurrentPages().length > 1) {
      wx.navigateBack({ delta: 1 })
      return
    }
    wx.reLaunch({ url: '/pages/workbench/index' })
  },

  onKeywordInput(event) {
    this.setData({ keyword: event.detail.value })
  },

  search() {
    this.loadProjects(true)
  },

  clearSearch() {
    this.setData({ keyword: '' })
    this.loadProjects(true)
  },

  retry() {
    this.loadProjects(true)
  },

  loadProjects(reset) {
    if (reset) {
      this.setData({ loading: true, failed: false, page: 1 })
    } else {
      this.setData({ loadingMore: true, failed: false })
    }
    const page = reset ? 1 : this.data.page + 1
    return projectApi.listProjects({
      keyword: this.data.keyword.trim(),
      page,
      pageSize: this.data.pageSize,
    }).then((response) => {
      const incoming = response.items.map((item) => this.presentProject(item))
      const projects = reset ? incoming : this.data.projects.concat(incoming)
      this.setData({
        projects,
        page: response.page,
        total: response.total,
        hasMore: response.page * response.pageSize < response.total,
        failed: false,
      })
    }).catch((error) => {
      this.setData({ failed: true })
      wx.showToast({ title: error.message || '项目加载失败', icon: 'none' })
    }).finally(() => {
      this.setData({ loading: false, loadingMore: false })
    })
  },

  openProject(event) {
    const id = event.currentTarget.dataset.id
    wx.navigateTo({ url: `/pages/project/detail/index?id=${id}` })
  },

  openCreate() {
    this.setData({
      formVisible: true,
      formMode: 'create',
      formId: null,
      formName: '',
      formCode: '',
      formDescription: '',
      formStatus: 'ACTIVE',
    })
  },

  openEdit(event) {
    const project = this.data.projects.find((item) => item.id === event.currentTarget.dataset.id)
    this.setData({
      formVisible: true,
      formMode: 'edit',
      formId: project.id,
      formName: project.name,
      formCode: project.code,
      formDescription: project.description || '',
      formStatus: project.status,
    })
  },

  presentProject(project) {
    const roleLabels = { MEMBER: '项目成员', RECTIFIER: '整改成员', MANAGER: '项目负责人' }
    const statusLabels = { ACTIVE: '进行中', INACTIVE: '已停用' }
    return Object.assign({}, project, {
      managerText: project.managerNames && project.managerNames.length ? project.managerNames.join('、') : '—',
      roleLabel: roleLabels[project.currentUserRole] || '项目成员',
      statusLabel: statusLabels[project.status] || project.status,
    })
  },

  closeForm() {
    if (!this.data.submitting) this.setData({ formVisible: false })
  },

  preventClose() {},

  onFormInput(event) {
    this.setData({ [event.currentTarget.dataset.field]: event.detail.value })
  },

  chooseStatus(event) {
    this.setData({ formStatus: event.currentTarget.dataset.status })
  },

  submitForm() {
    const name = this.data.formName.trim()
    const code = this.data.formCode.trim()
    const description = this.data.formDescription.trim()
    if (!name) return wx.showToast({ title: '请输入项目名称', icon: 'none' })
    if (name.length > 100) return wx.showToast({ title: '项目名称不能超过 100 个字符', icon: 'none' })
    if (this.data.formMode === 'create' && !code) return wx.showToast({ title: '请输入项目编码', icon: 'none' })
    if (code.length > 30) return wx.showToast({ title: '项目编码不能超过 30 个字符', icon: 'none' })
    if (description.length > 500) return wx.showToast({ title: '项目说明不能超过 500 个字符', icon: 'none' })
    if (this.data.submitting) return

    const isCreate = this.data.formMode === 'create'
    const payload = isCreate
      ? { name, code, description: description || null }
      : { name, description: description || null, status: this.data.formStatus }
    this.setData({ submitting: true })
    const request = isCreate ? projectApi.createProject(payload) : projectApi.updateProject(this.data.formId, payload)
    request.then((project) => {
      this.setData({ formVisible: false })
      wx.showToast({ title: isCreate ? '项目已创建' : '项目已保存', icon: 'success' })
      if (isCreate) {
        const user = authStore.getUser()
        if (user) recentProjectStore.saveRecentProject(project, user.id)
        wx.navigateTo({ url: `/pages/project/detail/index?id=${project.id}` })
      } else {
        this.loadProjects(true)
      }
    }).catch((error) => {
      wx.showToast({ title: error.message || '保存失败', icon: 'none' })
    }).finally(() => this.setData({ submitting: false }))
  },
})
