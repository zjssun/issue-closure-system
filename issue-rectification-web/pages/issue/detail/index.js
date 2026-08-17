const issueApi = require('../../../services/issue')
const attachmentApi = require('../../../services/attachment')
const authStore = require('../../../stores/auth')

const TYPE_LABELS = { QUALITY: '质量', SAFETY: '安全', SCHEDULE: '进度', OTHER: '其他' }
const PRIORITY_LABELS = { LOW: '低', MEDIUM: '中', HIGH: '高' }
const STATUS_LABELS = { PENDING_ASSIGNMENT: '待分配', PENDING_RECTIFICATION: '待整改', RECTIFYING: '整改中', PENDING_ACCEPTANCE: '待验收', CLOSED: '已关闭' }
const ACTION_LABELS = { CREATE: '登记问题', ASSIGN: '分配整改', REASSIGN: '重新分配', START: '开始整改', SUBMIT: '提交整改', APPROVE: '验收通过', REJECT: '退回整改' }

function uuidV4() {
  const bytes = Array.from({ length: 16 }, () => Math.floor(Math.random() * 256))
  bytes[6] = (bytes[6] & 0x0f) | 0x40
  bytes[8] = (bytes[8] & 0x3f) | 0x80
  const hex = bytes.map((value) => value.toString(16).padStart(2, '0')).join('')
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`
}
function todayText() { const d = new Date(); const p = (v) => String(v).padStart(2, '0'); return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}` }
function dateTimeText(value) { return value ? value.replace('T', ' ').slice(0, 16) : '—' }
function dateRangeText(startDate, endDate) { return (!startDate && !endDate) ? '未设置' : `${startDate || '未设置'} 至 ${endDate || '未设置'}` }
function fileSizeText(size) { if (size >= 1048576) return `${(size / 1048576).toFixed(size >= 10485760 ? 0 : 1)} MB`; if (size >= 1024) return `${(size / 1024).toFixed(1)} KB`; return `${size || 0} B` }

Page({
  data: {
    issueId: null, issue: null, loading: true, failed: false, refreshing: false, downloadingId: null,
    assignVisible: false, assigneeLoading: false, assigneeOptions: [], assigneeIndex: 0,
    assignForm: { rectificationStartDate: '', dueDate: '', comment: '' }, assignSubmitting: false, today: todayText(),
  },
  onLoad(options) {
    const issueId = Number(options.id)
    if (!Number.isInteger(issueId) || issueId <= 0) { wx.showToast({ title: '问题参数不正确', icon: 'none' }); this.goBack(); return }
    this.setData({ issueId })
  },
  onShow() {
    if (!this.data.issueId) return
    authStore.requireLogin().then((user) => { if (user) this.loadIssue() }).catch((error) => { if (error.statusCode !== 401) wx.showToast({ title: error.message || '登录状态加载失败', icon: 'none' }) })
  },
  goBack() { if (getCurrentPages().length > 1) return wx.navigateBack({ delta: 1 }); wx.reLaunch({ url: '/pages/issue/list/index' }) },
  retry() { this.loadIssue() },
  onRefresh() { this.setData({ refreshing: true }); this.loadIssue().finally(() => this.setData({ refreshing: false })) },
  loadIssue() {
    this.setData({ loading: true, failed: false })
    return issueApi.getIssue(this.data.issueId).then((issue) => this.setData({ issue: this.presentIssue(issue), failed: false }))
      .catch((error) => { this.setData({ failed: true, issue: null }); wx.showToast({ title: error.statusCode === 403 ? '你没有权限查看这个问题' : (error.message || '问题详情加载失败'), icon: 'none' }) })
      .finally(() => this.setData({ loading: false }))
  },
  presentIssue(issue) {
    const attachments = (issue.attachments || []).map((item) => Object.assign({}, item, { sizeText: fileSizeText(item.fileSize) }))
    const timeline = (issue.timeline || []).map((item) => {
      const oldName = item.oldAssignee ? item.oldAssignee.displayName : '未分配'
      const newName = item.newAssignee ? item.newAssignee.displayName : ''
      const newPeriod = dateRangeText(item.newRectificationStartDate, item.newDueDate)
      const oldPeriod = dateRangeText(item.oldRectificationStartDate, item.oldDueDate)
      const assignmentText = item.actionType === 'ASSIGN'
        ? `${oldName} → ${newName}；整改周期 ${newPeriod}`
        : (item.actionType === 'REASSIGN' ? `${oldName} → ${newName}；整改周期 ${oldPeriod} → ${newPeriod}` : '')
      return Object.assign({}, item, {
        actionLabel: item.roundNo && item.actionType === 'SUBMIT' ? `第 ${item.roundNo} 次提交整改`
          : (item.roundNo && item.actionType === 'REJECT' ? `第 ${item.roundNo} 次验收退回`
            : (item.roundNo && item.actionType === 'APPROVE' ? `第 ${item.roundNo} 次验收通过` : (ACTION_LABELS[item.actionType] || item.actionType))),
        operatorName: item.operator ? item.operator.displayName : '系统用户', createdAtText: dateTimeText(item.createdAt),
        statusChangeText: item.toStatus ? `${item.fromStatus ? (STATUS_LABELS[item.fromStatus] || item.fromStatus) : '无状态'} → ${STATUS_LABELS[item.toStatus] || item.toStatus}` : '',
        assignmentText, attachments: (item.attachments || []).map((file) => Object.assign({}, file, { sizeText: fileSizeText(file.fileSize) })),
      })
    })
    const available = issue.availableActions || []
    return Object.assign({}, issue, {
      typeLabel: TYPE_LABELS[issue.issueType] || issue.issueType, priorityLabel: PRIORITY_LABELS[issue.priority] || issue.priority,
      statusLabel: STATUS_LABELS[issue.status] || issue.status, creatorName: issue.creator ? issue.creator.displayName : '—',
      suggestedAssigneeName: issue.suggestedAssignee ? issue.suggestedAssignee.displayName : '未建议', assigneeName: issue.assignee ? issue.assignee.displayName : '待分配',
      rectificationStartDateText: issue.rectificationStartDate || '未设置', dueDateText: issue.dueDate || '未设置',
      rectificationPeriodText: dateRangeText(issue.rectificationStartDate, issue.dueDate), createdAtText: dateTimeText(issue.createdAt),
      updatedAtText: dateTimeText(issue.updatedAt), closedAtText: dateTimeText(issue.closedAt), locationText: issue.location || '未填写',
      attachments, timeline, canAssign: available.includes('ASSIGN'), canStart: available.includes('START'), canSubmit: available.includes('SUBMIT'),
      canReview: available.includes('APPROVE') || available.includes('REJECT'),
      assignLabel: issue.assignee ? '重新分配' : '分配', hasActions: available.length > 0,
    })
  },
  openProject() { if (this.data.issue && this.data.issue.project) wx.navigateTo({ url: `/pages/project/detail/index?id=${this.data.issue.project.id}` }) },
  openAttachment(event) {
    const attachmentId = Number(event.currentTarget.dataset.id); const previewable = event.currentTarget.dataset.preview === true || event.currentTarget.dataset.preview === 'true'
    if (!attachmentId || this.data.downloadingId) return
    this.setData({ downloadingId: attachmentId })
    const path = previewable ? `/api/attachments/${attachmentId}/preview` : `/api/attachments/${attachmentId}/download`
    attachmentApi.download(path).then((filePath) => {
      if (previewable) return wx.previewImage({ current: filePath, urls: [filePath] })
      wx.openDocument({ filePath, showMenu: true, fail: () => wx.showModal({ title: '文件已下载', content: '当前文件类型无法在小程序内打开。', showCancel: false }) })
    }).catch((error) => wx.showToast({ title: error.message || '附件打开失败', icon: 'none' })).finally(() => this.setData({ downloadingId: null }))
  },
  openAssign() {
    if (!this.data.issue || !this.data.issue.canAssign) return
    this.assignClientActionId = uuidV4(); this.assignVersion = this.data.issue.version
    this.setData({ assignVisible: true, assigneeLoading: true, assignForm: {
      rectificationStartDate: this.data.issue.rectificationStartDate || this.data.today,
      dueDate: this.data.issue.dueDate || '', comment: ''
    } })
    issueApi.getAssigneeOptions(this.data.issueId).then((options) => {
      const index = Math.max(0, (options || []).findIndex((item) => this.data.issue.assignee && item.userId === this.data.issue.assignee.id))
      this.setData({ assigneeOptions: options || [], assigneeIndex: index })
    }).catch((error) => { wx.showToast({ title: error.message || '整改成员加载失败', icon: 'none' }); this.setData({ assignVisible: false }) })
      .finally(() => this.setData({ assigneeLoading: false }))
  },
  closeAssign() { if (!this.data.assignSubmitting) this.setData({ assignVisible: false }) },
  stopBubble() {},
  onAssigneeChange(event) { this.setData({ assigneeIndex: Number(event.detail.value) }) },
  onAssignStartDate(event) {
    const rectificationStartDate = event.detail.value
    const dueDate = this.data.assignForm.dueDate
    this.setData({ 'assignForm.rectificationStartDate': rectificationStartDate,
      'assignForm.dueDate': dueDate && dueDate < rectificationStartDate ? '' : dueDate })
  },
  onAssignDueDate(event) { this.setData({ 'assignForm.dueDate': event.detail.value }) },
  onAssignComment(event) { this.setData({ 'assignForm.comment': event.detail.value }) },
  submitAssign() {
    const option = this.data.assigneeOptions[this.data.assigneeIndex]; const form = this.data.assignForm
    if (!option) return wx.showToast({ title: '请选择整改责任人', icon: 'none' })
    if (!form.rectificationStartDate) return wx.showToast({ title: '请选择整改开始日期', icon: 'none' })
    if (!form.dueDate) return wx.showToast({ title: '请选择整改结束日期', icon: 'none' })
    if (form.dueDate < form.rectificationStartDate) return wx.showToast({ title: '结束日期不能早于开始日期', icon: 'none' })
    if (this.data.assignSubmitting) return
    this.setData({ assignSubmitting: true })
    issueApi.assignIssue(this.data.issueId, { clientActionId: this.assignClientActionId, assigneeId: option.userId,
      rectificationStartDate: form.rectificationStartDate, dueDate: form.dueDate, comment: form.comment, version: this.assignVersion })
      .then(() => { wx.showToast({ title: '分配成功', icon: 'success' }); this.setData({ assignVisible: false }); return this.loadIssue() })
      .catch((error) => {
        if (error.code === 'ISSUE_VERSION_CONFLICT') wx.showModal({ title: '问题已更新', content: '问题已被其他人更新，请重新加载后再操作。', confirmText: '重新加载', success: (result) => { if (result.confirm) { this.setData({ assignVisible: false }); this.loadIssue() } } })
        else wx.showToast({ title: error.message || '分配失败', icon: 'none' })
      }).finally(() => this.setData({ assignSubmitting: false }))
  },
  openRectification() { wx.navigateTo({ url: `/pages/rectification/submit/index?issueId=${this.data.issueId}` }) },
  openReview() {
    if (!this.data.issue || !this.data.issue.canReview) return
    wx.navigateTo({ url: `/pages/acceptance/review/index?issueId=${this.data.issueId}` })
  },
})
