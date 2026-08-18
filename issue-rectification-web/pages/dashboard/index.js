const dashboardApi = require('../../services/dashboard')
const authStore = require('../../stores/auth')

const STATUS_LABELS = {
  PENDING_ASSIGNMENT: '待分配', PENDING_RECTIFICATION: '待整改', RECTIFYING: '整改中',
  PENDING_ACCEPTANCE: '待验收', CLOSED: '已关闭',
}
const PRIORITY_LABELS = { LOW: '低', MEDIUM: '中', HIGH: '高' }

function dateTimeText(value) {
  if (!value) return '—'
  return value.replace('T', ' ').replace('+08:00', '').slice(0, 16)
}

function widthPercent(value, max) {
  if (!max || !value) return '0%'
  return `${Math.max(4, Math.round(value * 100 / max))}%`
}

Page({
  data: {
    loading: true, refreshing: false, failed: false, noManagerProjects: false,
    projectOptions: [{ id: '', label: '全部负责项目' }], projectIndex: 0,
    startDate: '', endDate: '', defaultStartDate: '', defaultEndDate: '', maxRangeDays: 366,
    summary: null, metrics: [], statusDistribution: [], typeDistribution: [], priorityDistribution: [],
    assignees: [], trend: [], overdueTop: [],
  },

  onLoad(options) {
    const projectId = Number(options.projectId)
    this.initialProjectId = Number.isInteger(projectId) && projectId > 0 ? projectId : null
    this.initialized = false
  },

  onShow() {
    authStore.requireLogin().then((user) => {
      if (!user || this.initialized) return
      this.initialized = true
      this.loadOptions()
    }).catch((error) => {
      if (error.statusCode !== 401) wx.showToast({ title: error.message || '登录状态加载失败', icon: 'none' })
    })
  },

  goBack() {
    if (getCurrentPages().length > 1) return wx.navigateBack({ delta: 1 })
    wx.reLaunch({ url: '/pages/workbench/index' })
  },

  loadOptions() {
    this.setData({ loading: true, failed: false })
    dashboardApi.getOptions().then((options) => {
      const projects = options.managerProjects || []
      const projectOptions = [{ id: '', label: '全部负责项目' }].concat(projects.map((item) => ({
        id: item.id, label: `${item.name}（${item.code}）`,
      })))
      let projectIndex = 0
      if (this.initialProjectId) {
        const found = projectOptions.findIndex((item) => item.id === this.initialProjectId)
        if (found > 0) projectIndex = found
      }
      this.setData({
        projectOptions, projectIndex,
        startDate: options.defaultStartDate, endDate: options.defaultEndDate,
        defaultStartDate: options.defaultStartDate, defaultEndDate: options.defaultEndDate,
        maxRangeDays: options.maxRangeDays || 366, noManagerProjects: projects.length === 0,
      })
      if (!projects.length) return null
      return this.loadSummary()
    }).catch((error) => {
      this.setData({ failed: true })
      wx.showToast({ title: error.message || '统计看板加载失败', icon: 'none' })
    }).finally(() => this.setData({ loading: false, refreshing: false }))
  },

  loadSummary() {
    const selected = this.data.projectOptions[this.data.projectIndex]
    const query = { startDate: this.data.startDate, endDate: this.data.endDate }
    if (selected && selected.id) query.projectId = selected.id
    this.setData({ loading: true, failed: false })
    return dashboardApi.getSummary(query).then((summary) => this.presentSummary(summary)).catch((error) => {
      this.setData({ failed: true, summary: null })
      wx.showToast({ title: error.message || '统计数据加载失败', icon: 'none' })
    }).finally(() => this.setData({ loading: false, refreshing: false }))
  },

  presentSummary(summary) {
    const rateText = summary.onTimeClosureRate === null || summary.onTimeClosureRate === undefined
      ? '--' : `${(Number(summary.onTimeClosureRate) * 100).toFixed(1)}%`
    const metrics = [
      { key: 'total', label: '问题总数', value: summary.total, tone: 'blue' },
      { key: 'pending', label: '待处理', value: summary.pending, tone: 'orange' },
      { key: 'acceptance', label: '待验收', value: summary.pendingAcceptance, tone: 'cyan' },
      { key: 'closed', label: '已关闭', value: summary.closed, tone: 'green' },
      { key: 'overdue', label: '超期', value: summary.overdue, tone: 'red' },
      { key: 'rate', label: '按期关闭率', value: rateText, tone: 'purple', disabled: true },
    ]
    const presentDistribution = (items) => {
      const max = Math.max(0, ...(items || []).map((item) => item.count || 0))
      return (items || []).map((item) => Object.assign({}, item, { width: widthPercent(item.count, max) }))
    }
    const maxTrend = Math.max(0, ...(summary.trend || []).map((item) => Math.max(item.created || 0, item.closed || 0)))
    const trend = (summary.trend || []).map((item) => Object.assign({}, item, {
      dateText: item.date.slice(5), createdWidth: widthPercent(item.created, maxTrend), closedWidth: widthPercent(item.closed, maxTrend),
    }))
    const overdueTop = (summary.overdueTop || []).map((item) => Object.assign({}, item, {
      statusLabel: STATUS_LABELS[item.status] || item.status, priorityLabel: PRIORITY_LABELS[item.priority] || item.priority,
    }))
    this.setData({
      summary: Object.assign({}, summary, { generatedAtText: dateTimeText(summary.generatedAt) }), metrics,
      statusDistribution: presentDistribution(summary.byStatus), typeDistribution: presentDistribution(summary.byType),
      priorityDistribution: presentDistribution(summary.byPriority), assignees: summary.byAssignee || [], trend, overdueTop, failed: false,
    })
  },

  onProjectChange(event) { this.setData({ projectIndex: Number(event.detail.value) }) },
  onDateChange(event) { this.setData({ [event.currentTarget.dataset.field]: event.detail.value }) },
  search() {
    if (!this.data.startDate || !this.data.endDate) return wx.showToast({ title: '请选择完整的日期范围', icon: 'none' })
    this.loadSummary()
  },
  reset() {
    this.initialProjectId = null
    this.setData({ projectIndex: 0, startDate: this.data.defaultStartDate, endDate: this.data.defaultEndDate }, () => this.loadSummary())
  },
  onRefresh() { this.setData({ refreshing: true }); this.loadSummary() },
  retry() { this.loadOptions() },

  openMetric(event) {
    const key = event.currentTarget.dataset.key
    if (key === 'rate') return
    const selected = this.data.projectOptions[this.data.projectIndex]
    const query = { managedOnly: 'true', createdFrom: this.data.startDate, createdTo: this.data.endDate }
    if (selected && selected.id) query.projectId = selected.id
    if (key === 'pending') query.statusGroup = 'PENDING'
    if (key === 'acceptance') query.status = 'PENDING_ACCEPTANCE'
    if (key === 'closed') query.status = 'CLOSED'
    if (key === 'overdue') query.overdue = 'true'
    const suffix = Object.keys(query).map((name) => `${name}=${encodeURIComponent(query[name])}`).join('&')
    wx.navigateTo({ url: `/pages/issue/list/index?${suffix}` })
  },

  openIssue(event) { wx.navigateTo({ url: `/pages/issue/detail/index?id=${event.currentTarget.dataset.id}` }) },
})