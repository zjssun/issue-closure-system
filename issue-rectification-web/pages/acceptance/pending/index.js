const acceptanceApi = require('../../../services/acceptance')
const authStore = require('../../../stores/auth')

const TYPE_LABELS = { QUALITY: '质量', SAFETY: '安全', SCHEDULE: '进度', OTHER: '其他' }
const PRIORITY_LABELS = { LOW: '低', MEDIUM: '中', HIGH: '高' }
function dateTimeText(value) { return value ? value.replace('T', ' ').slice(0, 16) : '—' }
function dateRangeText(startDate, endDate) { return (!startDate && !endDate) ? '未设置周期' : `${startDate || '未设置'} 至 ${endDate || '未设置'}` }

Page({
  data: {
    loading: true, failed: false, refreshing: false, loadingMore: false,
    items: [], page: 0, pageSize: 20, total: 0, hasMore: true, noManagerProjects: false,
    projectOptions: [{ id: '', label: '全部负责项目' }],
    typeOptions: [{ value: '', label: '全部类型' }],
    priorityOptions: [{ value: '', label: '全部优先级' }],
    filters: { keyword: '', projectIndex: 0, typeIndex: 0, priorityIndex: 0 },
    filterExpanded: false,
  },

  onLoad() {
    this.requestSerial = 0
    this.hasShown = false
    this.loadPage()
  },

  onShow() {
    if (!this.hasShown) { this.hasShown = true; return }
    if (!this.data.loading) this.loadItems(true)
  },

  loadPage() {
    this.setData({ loading: true, failed: false })
    Promise.all([authStore.requireLogin(), acceptanceApi.getOptions()]).then(([user, options]) => {
      if (!user) return null
      const managers = options.managerProjects || []
      const projectOptions = [{ id: '', label: '全部负责项目' }].concat(managers.map((item) => ({ id: item.id, label: `${item.name}（${item.code}）` })))
      const typeOptions = [{ value: '', label: '全部类型' }].concat((options.issueTypes || []).map((item) => ({ value: item.value, label: item.label })))
      const priorityOptions = [{ value: '', label: '全部优先级' }].concat((options.priorities || []).map((item) => ({ value: item.value, label: item.label })))
      this.setData({ projectOptions, typeOptions, priorityOptions, noManagerProjects: managers.length === 0 })
      return managers.length ? this.loadItems(true) : null
    }).catch((error) => {
      this.setData({ failed: true, items: [] })
      wx.showToast({ title: error.message || '待验收任务加载失败', icon: 'none' })
    }).finally(() => this.setData({ loading: false, refreshing: false }))
  },

  buildQuery(page) {
    const { filters, projectOptions, typeOptions, priorityOptions, pageSize } = this.data
    const query = { page, pageSize }
    const keyword = filters.keyword.trim()
    if (keyword) query.keyword = keyword
    const project = projectOptions[filters.projectIndex]
    if (project && project.id) query.projectId = project.id
    const type = typeOptions[filters.typeIndex]
    if (type && type.value) query.issueType = type.value
    const priority = priorityOptions[filters.priorityIndex]
    if (priority && priority.value) query.priority = priority.value
    return query
  },

  loadItems(reset) {
    if (this.data.noManagerProjects) return Promise.resolve()
    if (this.data.loadingMore && !reset) return Promise.resolve()
    const page = reset ? 1 : this.data.page + 1
    if (!reset && !this.data.hasMore) return Promise.resolve()
    const serial = ++this.requestSerial
    if (!reset) this.setData({ loadingMore: true })
    return acceptanceApi.listPending(this.buildQuery(page)).then((response) => {
      if (serial !== this.requestSerial) return
      const next = (response.items || []).map((item) => this.present(item))
      const items = reset ? next : this.data.items.concat(next)
      this.setData({
        items, page: response.page, pageSize: response.pageSize, total: response.total,
        hasMore: response.page * response.pageSize < response.total, failed: false,
      })
    }).catch((error) => {
      if (serial !== this.requestSerial) return
      if (reset) this.setData({ failed: true, items: [] })
      wx.showToast({ title: error.message || '待验收任务加载失败', icon: 'none' })
    }).finally(() => {
      if (serial === this.requestSerial) this.setData({ loadingMore: false, refreshing: false })
    })
  },

  present(item) {
    return Object.assign({}, item, {
      typeLabel: TYPE_LABELS[item.issueType] || item.issueType,
      priorityLabel: PRIORITY_LABELS[item.priority] || item.priority,
      assigneeName: item.assignee ? item.assignee.displayName : '未分配',
      rectificationPeriodText: dateRangeText(item.rectificationStartDate, item.dueDate),
      latestSubmitAtText: dateTimeText(item.latestSubmitAt),
    })
  },

  toggleFilters() { this.setData({ filterExpanded: !this.data.filterExpanded }) },
  onKeyword(event) { this.setData({ 'filters.keyword': event.detail.value }) },
  search() { this.loadItems(true) },
  onPicker(event) {
    const field = event.currentTarget.dataset.field
    this.setData({ [`filters.${field}`]: Number(event.detail.value) }, () => this.loadItems(true))
  },
  resetFilters() {
    this.setData({ filters: { keyword: '', projectIndex: 0, typeIndex: 0, priorityIndex: 0 } }, () => this.loadItems(true))
  },
  onRefresh() {
    this.setData({ refreshing: true })
    if (this.data.noManagerProjects) this.loadPage()
    else this.loadItems(true)
  },
  onReachBottom() { this.loadItems(false) },
  retry() { this.loadPage() },
  goBack() { if (getCurrentPages().length > 1) return wx.navigateBack({ delta: 1 }); wx.reLaunch({ url: '/pages/workbench/index' }) },
  openIssue(event) { wx.navigateTo({ url: `/pages/issue/detail/index?id=${event.currentTarget.dataset.id}` }) },
  openReview(event) { wx.navigateTo({ url: `/pages/acceptance/review/index?issueId=${event.currentTarget.dataset.id}` }) },
})
