const issueApi = require('../../../services/issue')
const authStore = require('../../../stores/auth')

const TYPE_LABELS = { QUALITY: '质量', SAFETY: '安全', SCHEDULE: '进度', OTHER: '其他' }
const PRIORITY_LABELS = { LOW: '低', MEDIUM: '中', HIGH: '高' }
const STATUS_LABELS = {
  PENDING_ASSIGNMENT: '待分配',
  PENDING_RECTIFICATION: '待整改',
  RECTIFYING: '整改中',
  PENDING_ACCEPTANCE: '待验收',
  CLOSED: '已关闭',
}

function dateTimeText(value) {
  return value ? value.replace('T', ' ').slice(0, 16) : '—'
}

Page({
  data: {
    loading: true,
    refreshing: false,
    loadingMore: false,
    failed: false,
    filterExpanded: false,
    items: [],
    page: 1,
    pageSize: 20,
    total: 0,
    hasMore: false,
    canCreate: false,
    projectOptions: [{ id: '', label: '全部项目' }],
    typeOptions: [{ value: '', label: '全部类型' }],
    priorityOptions: [{ value: '', label: '全部紧急程度' }],
    statusOptions: [{ value: '', label: '全部状态' }],
    overdueOptions: [{ value: '', label: '全部' }, { value: 'true', label: '仅超期' }, { value: 'false', label: '未超期/已关闭' }],
    filters: {
      keyword: '', projectIndex: 0, typeIndex: 0, priorityIndex: 0, statusIndex: 0,
      assigneeId: '', overdueIndex: 0, createdFrom: '', createdTo: '',
    },
  },

  onLoad(options) {
    const projectId = Number(options.projectId)
    this.initialProjectId = Number.isInteger(projectId) && projectId > 0 ? projectId : null
    this.initialized = false
  },

  onShow() {
    authStore.requireLogin().then((user) => {
      if (!user) return
      if (!this.initialized) {
        this.initialized = true
        this.loadOptionsAndIssues()
      }
    }).catch((error) => {
      if (error.statusCode !== 401) wx.showToast({ title: error.message || '登录状态加载失败', icon: 'none' })
    })
  },

  goBack() {
    if (getCurrentPages().length > 1) return wx.navigateBack({ delta: 1 })
    wx.reLaunch({ url: '/pages/workbench/index' })
  },

  goWorkbench() { wx.reLaunch({ url: '/pages/workbench/index' }) },
  goProjects() { wx.navigateTo({ url: '/pages/project/list/index' }) },
  showUnavailable() { wx.showToast({ title: '待办功能将在后续章节开放', icon: 'none' }) },

  loadOptionsAndIssues() {
    this.setData({ loading: true, failed: false })
    issueApi.getOptions().then((options) => {
      const projectOptions = [{ id: '', label: '全部项目' }].concat((options.accessibleProjects || []).map((item) => ({
        id: item.id,
        label: `${item.name}（${item.code}）`,
      })))
      const typeOptions = [{ value: '', label: '全部类型' }].concat(options.issueTypes || [])
      const priorityOptions = [{ value: '', label: '全部紧急程度' }].concat(options.priorities || [])
      const statusOptions = [{ value: '', label: '全部状态' }].concat(options.statuses || [])
      let projectIndex = 0
      if (this.initialProjectId) {
        const index = projectOptions.findIndex((item) => item.id === this.initialProjectId)
        if (index >= 0) projectIndex = index
      }
      this.setData({
        projectOptions, typeOptions, priorityOptions, statusOptions,
        'filters.projectIndex': projectIndex,
        canCreate: Boolean(options.creatableProjects && options.creatableProjects.length),
      })
      return this.loadIssues(true)
    }).catch((error) => {
      this.setData({ failed: true, items: [] })
      wx.showToast({ title: error.message || '问题列表加载失败', icon: 'none' })
    }).finally(() => this.setData({ loading: false, refreshing: false }))
  },

  buildQuery(page) {
    const { filters, projectOptions, typeOptions, priorityOptions, statusOptions, overdueOptions, pageSize } = this.data
    const query = { page, pageSize }
    const keyword = filters.keyword.trim()
    const assigneeId = filters.assigneeId.trim()
    if (keyword) query.keyword = keyword
    if (projectOptions[filters.projectIndex] && projectOptions[filters.projectIndex].id) query.projectId = projectOptions[filters.projectIndex].id
    if (typeOptions[filters.typeIndex] && typeOptions[filters.typeIndex].value) query.issueType = typeOptions[filters.typeIndex].value
    if (priorityOptions[filters.priorityIndex] && priorityOptions[filters.priorityIndex].value) query.priority = priorityOptions[filters.priorityIndex].value
    if (statusOptions[filters.statusIndex] && statusOptions[filters.statusIndex].value) query.status = statusOptions[filters.statusIndex].value
    if (assigneeId) query.assigneeId = assigneeId
    if (overdueOptions[filters.overdueIndex] && overdueOptions[filters.overdueIndex].value) query.overdue = overdueOptions[filters.overdueIndex].value
    if (filters.createdFrom) query.createdFrom = filters.createdFrom
    if (filters.createdTo) query.createdTo = filters.createdTo
    return query
  },

  loadIssues(reset) {
    if (this.data.loadingMore) return Promise.resolve()
    const page = reset ? 1 : this.data.page + 1
    if (!reset && !this.data.hasMore) return Promise.resolve()
    if (reset) this.setData({ failed: false })
    else this.setData({ loadingMore: true })
    return issueApi.listIssues(this.buildQuery(page)).then((response) => {
      const presented = (response.items || []).map((item) => this.presentIssue(item))
      const items = reset ? presented : this.data.items.concat(presented)
      this.setData({
        items,
        page: response.page,
        pageSize: response.pageSize,
        total: response.total,
        hasMore: response.page * response.pageSize < response.total,
        failed: false,
      })
    }).catch((error) => {
      if (reset) this.setData({ failed: true, items: [] })
      wx.showToast({ title: error.message || '问题列表加载失败', icon: 'none' })
    }).finally(() => this.setData({ loadingMore: false, refreshing: false }))
  },

  presentIssue(item) {
    return Object.assign({}, item, {
      typeLabel: TYPE_LABELS[item.issueType] || item.issueType,
      priorityLabel: PRIORITY_LABELS[item.priority] || item.priority,
      statusLabel: STATUS_LABELS[item.status] || item.status,
      assigneeText: item.assigneeName || '待分配',
      dueDateText: item.dueDate || '未设置',
      createdAtText: dateTimeText(item.createdAt),
    })
  },

  onRefresh() {
    this.setData({ refreshing: true })
    this.loadIssues(true)
  },
  onReachBottom() { this.loadIssues(false) },
  retry() { this.loadOptionsAndIssues() },
  toggleFilters() { this.setData({ filterExpanded: !this.data.filterExpanded }) },
  onKeywordInput(event) { this.setData({ 'filters.keyword': event.detail.value }) },
  onAssigneeInput(event) { this.setData({ 'filters.assigneeId': event.detail.value.replace(/\D/g, '') }) },
  search() { this.loadIssues(true) },
  onPickerChange(event) {
    const field = event.currentTarget.dataset.field
    this.setData({ [`filters.${field}`]: Number(event.detail.value) }, () => this.loadIssues(true))
  },
  onDateChange(event) {
    const field = event.currentTarget.dataset.field
    this.setData({ [`filters.${field}`]: event.detail.value }, () => this.loadIssues(true))
  },
  clearDate(event) {
    const field = event.currentTarget.dataset.field
    this.setData({ [`filters.${field}`]: '' }, () => this.loadIssues(true))
  },
  resetFilters() {
    this.initialProjectId = null
    this.setData({
      filters: { keyword: '', projectIndex: 0, typeIndex: 0, priorityIndex: 0, statusIndex: 0, assigneeId: '', overdueIndex: 0, createdFrom: '', createdTo: '' },
    }, () => this.loadIssues(true))
  },
  openIssue(event) { wx.navigateTo({ url: `/pages/issue/detail/index?id=${event.currentTarget.dataset.id}` }) },
  createIssue() {
    if (!this.data.canCreate) return wx.showToast({ title: '当前没有可登记问题的项目', icon: 'none' })
    const selected = this.data.projectOptions[this.data.filters.projectIndex]
    const suffix = selected && selected.id ? `?projectId=${selected.id}` : ''
    wx.navigateTo({ url: `/pages/issue/create/index${suffix}` })
  },
})