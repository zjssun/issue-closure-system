const issueApi = require('../../../services/issue')
const attachmentApi = require('../../../services/attachment')
const authStore = require('../../../stores/auth')

const MAX_FILES = 6
const STATUS_LABELS = { PENDING_ASSIGNMENT: '待分配', PENDING_RECTIFICATION: '待整改', RECTIFYING: '整改中', PENDING_ACCEPTANCE: '待验收', CLOSED: '已关闭' }
function uuidV4() { const b = Array.from({ length: 16 }, () => Math.floor(Math.random() * 256)); b[6] = (b[6] & 15) | 64; b[8] = (b[8] & 63) | 128; const h = b.map((v) => v.toString(16).padStart(2, '0')).join(''); return `${h.slice(0,8)}-${h.slice(8,12)}-${h.slice(12,16)}-${h.slice(16,20)}-${h.slice(20)}` }
function fileSizeText(size) { if (size >= 1048576) return `${(size / 1048576).toFixed(size >= 10485760 ? 0 : 1)} MB`; if (size >= 1024) return `${(size / 1024).toFixed(1)} KB`; return `${size || 0} B` }
function dateRangeText(startDate, endDate) { return (!startDate && !endDate) ? '未设置' : `${startDate || '未设置'} 至 ${endDate || '未设置'}` }

Page({
  data: { issueId: null, issue: null, loading: true, failed: false, starting: false, submitting: false, description: '', files: [], dirty: false },
  onLoad(options) {
    const issueId = Number(options.issueId || options.id)
    if (!Number.isInteger(issueId) || issueId <= 0) { wx.showToast({ title: '问题参数不正确', icon: 'none' }); this.goBack(); return }
    this.uploadTasks = {}; this.startClientActionId = uuidV4(); this.submitClientActionId = uuidV4(); this.setData({ issueId }); this.loadIssue()
  },
  onUnload() { Object.values(this.uploadTasks || {}).forEach((task) => { if (task && task.abort) task.abort() }) },
  goBack() { if (getCurrentPages().length > 1) return wx.navigateBack({ delta: 1 }); wx.reLaunch({ url: `/pages/issue/detail/index?id=${this.data.issueId}` }) },
  loadIssue() {
    this.setData({ loading: true, failed: false })
    return authStore.requireLogin().then((user) => user && issueApi.getIssue(this.data.issueId)).then((issue) => {
      if (!issue) return
      const available = issue.availableActions || []
      this.setData({ issue: Object.assign({}, issue, { statusLabel: STATUS_LABELS[issue.status] || issue.status, assigneeName: issue.assignee ? issue.assignee.displayName : '未分配', rectificationPeriodText: dateRangeText(issue.rectificationStartDate, issue.dueDate), canStart: available.includes('START'), canSubmit: available.includes('SUBMIT') }) })
    }).catch((error) => { this.setData({ failed: true }); wx.showToast({ title: error.message || '整改任务加载失败', icon: 'none' }) }).finally(() => this.setData({ loading: false }))
  },
  retry() { this.loadIssue() },
  onDescription(event) { this.setData({ description: event.detail.value, dirty: true }); this.enableLeaveAlert() },
  enableLeaveAlert() { if (this.alertEnabled || !wx.enableAlertBeforeUnload) return; wx.enableAlertBeforeUnload({ message: '整改内容尚未提交，确认离开吗？' }); this.alertEnabled = true },
  disableLeaveAlert() { if (this.alertEnabled && wx.disableAlertBeforeUnload) wx.disableAlertBeforeUnload(); this.alertEnabled = false },
  startRectification() {
    if (!this.data.issue || !this.data.issue.canStart || this.data.starting) return
    this.setData({ starting: true })
    issueApi.startRectification(this.data.issueId, { clientActionId: this.startClientActionId, version: this.data.issue.version })
      .then(() => { wx.showToast({ title: '已开始整改', icon: 'success' }); this.startClientActionId = uuidV4(); return this.loadIssue() })
      .catch((error) => this.handleActionError(error, '开始整改失败')).finally(() => this.setData({ starting: false }))
  },
  chooseFiles() {
    const remain = MAX_FILES - this.data.files.length
    if (remain <= 0) return wx.showToast({ title: '每次最多上传 6 个附件', icon: 'none' })
    wx.chooseMessageFile({ count: remain, type: 'all', success: (result) => {
      const additions = (result.tempFiles || []).map((file) => ({ key: `${Date.now()}_${Math.random()}`, name: file.name || '未命名文件', path: file.path, size: file.size || 0, sizeText: fileSizeText(file.size), progress: 0, status: 'waiting', attachmentId: null, error: '' }))
      this.setData({ files: this.data.files.concat(additions), dirty: true }); this.enableLeaveAlert(); additions.forEach((file) => this.uploadOne(file.key))
    } })
  },
  uploadOne(key) {
    const index = this.data.files.findIndex((file) => file.key === key); if (index < 0 || !this.data.issue) return
    const file = this.data.files[index]; this.setData({ [`files[${index}].status`]: 'uploading', [`files[${index}].progress`]: 0, [`files[${index}].error`]: '' })
    const task = attachmentApi.uploadRectification(this.data.issue.project.id, this.data.issueId, file.path, (progress) => { const current = this.data.files.findIndex((item) => item.key === key); if (current >= 0) this.setData({ [`files[${current}].progress`]: progress }) })
    this.uploadTasks[key] = task
    task.then((attachment) => { const current = this.data.files.findIndex((item) => item.key === key); if (current >= 0) this.setData({ [`files[${current}].status`]: 'success', [`files[${current}].progress`]: 100, [`files[${current}].attachmentId`]: attachment.id }) })
      .catch((error) => { const current = this.data.files.findIndex((item) => item.key === key); if (current >= 0) this.setData({ [`files[${current}].status`]: error.code === 'UPLOAD_ABORTED' ? 'cancelled' : 'failed', [`files[${current}].error`]: error.message || '上传失败' }) })
      .finally(() => { delete this.uploadTasks[key] })
  },
  retryFile(event) { this.uploadOne(event.currentTarget.dataset.key) },
  removeFile(event) {
    const key = event.currentTarget.dataset.key; const file = this.data.files.find((item) => item.key === key); if (!file) return
    if (this.uploadTasks[key] && this.uploadTasks[key].abort) this.uploadTasks[key].abort()
    const remove = () => this.setData({ files: this.data.files.filter((item) => item.key !== key), dirty: true })
    if (file.attachmentId) attachmentApi.deleteTemp(file.attachmentId).catch(() => {}).finally(remove); else remove()
  },
  submit() {
    if (!this.data.issue || !this.data.issue.canSubmit || this.data.submitting) return
    if (!this.data.description.trim()) return wx.showToast({ title: '请输入整改说明', icon: 'none' })
    if (this.data.files.some((file) => file.status === 'uploading' || file.status === 'waiting')) return wx.showToast({ title: '请等待附件上传完成', icon: 'none' })
    if (this.data.files.some((file) => file.status !== 'success')) return wx.showToast({ title: '请移除或重试上传失败的附件', icon: 'none' })
    const attachmentIds = this.data.files.map((file) => file.attachmentId).filter(Boolean)
    this.setData({ submitting: true })
    issueApi.submitRectification(this.data.issueId, { clientActionId: this.submitClientActionId, description: this.data.description, attachmentIds, version: this.data.issue.version })
      .then(() => { this.disableLeaveAlert(); this.setData({ dirty: false }); wx.showToast({ title: '已提交验收', icon: 'success' }); setTimeout(() => this.goBack(), 500) })
      .catch((error) => this.handleActionError(error, '提交整改失败')).finally(() => this.setData({ submitting: false }))
  },
  handleActionError(error, fallback) {
    if (error.code === 'ISSUE_VERSION_CONFLICT') wx.showModal({ title: '问题已更新', content: '问题已被其他人更新。重新加载会保留整改说明和已上传附件。', confirmText: '重新加载', success: (result) => { if (result.confirm) this.loadIssue() } })
    else wx.showToast({ title: error.message || fallback, icon: 'none' })
  },
})