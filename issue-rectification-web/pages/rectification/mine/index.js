const rectificationApi = require('../../../services/rectification')
const issueApi = require('../../../services/issue')
const authStore = require('../../../stores/auth')

const STATUS_LABELS = { PENDING_RECTIFICATION: '待整改', RECTIFYING: '整改中', PENDING_ACCEPTANCE: '待验收' }
const PRIORITY_LABELS = { LOW: '低', MEDIUM: '中', HIGH: '高' }
function dateTimeText(value) { return value ? value.replace('T', ' ').slice(0, 16) : '—' }
function dateRangeText(startDate, endDate) { return (!startDate && !endDate) ? '未设置周期' : `${startDate || '未设置'} 至 ${endDate || '未设置'}` }

Page({
  data: {
    loading: true, failed: false, refreshing: false, loadingMore: false, items: [], page: 0, pageSize: 20, total: 0, hasMore: true,
    projectOptions: [{ id: '', label: '全部项目' }], statusOptions: [{ value: '', label: '全部状态' }, { value: 'PENDING_RECTIFICATION', label: '待整改' }, { value: 'RECTIFYING', label: '整改中' }, { value: 'PENDING_ACCEPTANCE', label: '待验收' }],
    overdueOptions: [{ value: '', label: '全部期限' }, { value: 'true', label: '只看超期' }, { value: 'false', label: '未超期' }],
    filters: { keyword: '', projectIndex: 0, statusIndex: 0, overdueIndex: 0 }, filterExpanded: false,
  },
  onLoad() { this.requestSerial = 0; this.loadPage() },
  loadPage() {
    this.setData({ loading: true, failed: false })
    Promise.all([authStore.requireLogin(), issueApi.getOptions()]).then(([user, options]) => {
      if (!user) return
      const projects = [{ id: '', label: '全部项目' }].concat((options.accessibleProjects || []).filter((item) => item.currentUserRole === 'RECTIFIER').map((item) => ({ id: item.id, label: `${item.name}（${item.code}）` })))
      this.setData({ projectOptions: projects }); return this.loadItems(true)
    }).catch((error) => { this.setData({ failed: true, items: [] }); wx.showToast({ title: error.message || '整改任务加载失败', icon: 'none' }) }).finally(() => this.setData({ loading: false }))
  },
  buildQuery(page) {
    const { filters, projectOptions, statusOptions, overdueOptions, pageSize } = this.data; const query = { page, pageSize }; const keyword = filters.keyword.trim()
    if (keyword) query.keyword = keyword
    const project = projectOptions[filters.projectIndex]; if (project && project.id) query.projectId = project.id
    const status = statusOptions[filters.statusIndex]; if (status && status.value) query.status = status.value
    const overdue = overdueOptions[filters.overdueIndex]; if (overdue && overdue.value) query.overdue = overdue.value
    return query
  },
  loadItems(reset) {
    if (this.data.loadingMore && !reset) return Promise.resolve()
    const page = reset ? 1 : this.data.page + 1; if (!reset && !this.data.hasMore) return Promise.resolve()
    const serial = ++this.requestSerial
    if (!reset) this.setData({ loadingMore: true })
    return rectificationApi.listMine(this.buildQuery(page)).then((response) => {
      if (serial !== this.requestSerial) return
      const next = (response.items || []).map((item) => this.present(item)); const items = reset ? next : this.data.items.concat(next)
      this.setData({ items, page: response.page, pageSize: response.pageSize, total: response.total, hasMore: response.page * response.pageSize < response.total, failed: false })
    }).catch((error) => { if (serial !== this.requestSerial) return; if (reset) this.setData({ failed: true, items: [] }); wx.showToast({ title: error.message || '整改任务加载失败', icon: 'none' }) })
      .finally(() => { if (serial === this.requestSerial) this.setData({ loadingMore: false, refreshing: false }) })
  },
  present(item) { const actions = item.availableActions || []; return Object.assign({}, item, { statusLabel: STATUS_LABELS[item.status] || item.status, priorityLabel: PRIORITY_LABELS[item.priority] || item.priority, rectificationPeriodText: dateRangeText(item.rectificationStartDate, item.dueDate), updatedAtText: dateTimeText(item.updatedAt), canProcess: actions.includes('START') || actions.includes('SUBMIT') }) },
  toggleFilters() { this.setData({ filterExpanded: !this.data.filterExpanded }) },
  onKeyword(event) { this.setData({ 'filters.keyword': event.detail.value }) },
  search() { this.loadItems(true) },
  onPicker(event) { const field = event.currentTarget.dataset.field; this.setData({ [`filters.${field}`]: Number(event.detail.value) }, () => this.loadItems(true)) },
  resetFilters() { this.setData({ filters: { keyword: '', projectIndex: 0, statusIndex: 0, overdueIndex: 0 } }, () => this.loadItems(true)) },
  onRefresh() { this.setData({ refreshing: true }); this.loadItems(true) },
  onReachBottom() { this.loadItems(false) },
  retry() { this.loadPage() },
  goBack() { if (getCurrentPages().length > 1) return wx.navigateBack({ delta: 1 }); wx.reLaunch({ url: '/pages/workbench/index' }) },
  openIssue(event) { wx.navigateTo({ url: `/pages/issue/detail/index?id=${event.currentTarget.dataset.id}` }) },
  processIssue(event) { wx.navigateTo({ url: `/pages/rectification/submit/index?issueId=${event.currentTarget.dataset.id}` }) },
})