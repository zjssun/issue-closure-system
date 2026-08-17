const issueApi = require('../../../services/issue')
const attachmentApi = require('../../../services/attachment')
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
const ACTION_LABELS = { CREATE: '登记问题' }

function dateTimeText(value) {
  return value ? value.replace('T', ' ').slice(0, 16) : '—'
}

function fileSizeText(size) {
  if (size >= 1024 * 1024) return `${(size / 1024 / 1024).toFixed(size >= 10 * 1024 * 1024 ? 0 : 1)} MB`
  if (size >= 1024) return `${(size / 1024).toFixed(1)} KB`
  return `${size || 0} B`
}

Page({
  data: { issueId: null, issue: null, loading: true, failed: false, downloadingId: null },

  onLoad(options) {
    const issueId = Number(options.id)
    if (!Number.isInteger(issueId) || issueId <= 0) {
      wx.showToast({ title: '问题参数不正确', icon: 'none' })
      this.goBack()
      return
    }
    this.setData({ issueId })
  },

  onShow() {
    if (!this.data.issueId) return
    authStore.requireLogin().then((user) => { if (user) this.loadIssue() }).catch((error) => {
      if (error.statusCode !== 401) wx.showToast({ title: error.message || '登录状态加载失败', icon: 'none' })
    })
  },

  goBack() {
    if (getCurrentPages().length > 1) return wx.navigateBack({ delta: 1 })
    wx.reLaunch({ url: '/pages/issue/list/index' })
  },
  retry() { this.loadIssue() },
  onRefresh() { this.loadIssue().finally(() => wx.stopPullDownRefresh()) },

  loadIssue() {
    this.setData({ loading: true, failed: false })
    return issueApi.getIssue(this.data.issueId).then((issue) => {
      this.setData({ issue: this.presentIssue(issue), failed: false })
    }).catch((error) => {
      this.setData({ failed: true, issue: null })
      const message = error.statusCode === 403 ? '你没有权限查看这个问题' : (error.message || '问题详情加载失败')
      wx.showToast({ title: message, icon: 'none' })
    }).finally(() => this.setData({ loading: false }))
  },

  presentIssue(issue) {
    const attachments = (issue.attachments || []).map((item) => Object.assign({}, item, { sizeText: fileSizeText(item.fileSize) }))
    const timeline = (issue.timeline || []).map((item) => ({
      id: item.id,
      actionLabel: ACTION_LABELS[item.actionType] || item.actionType,
      operatorName: item.operatorName || '系统用户',
      createdAtText: dateTimeText(item.createdAt),
      detail: item.detail || '',
      statusChangeText: item.toStatus ? `${item.fromStatus ? (STATUS_LABELS[item.fromStatus] || item.fromStatus) : '无状态'} → ${STATUS_LABELS[item.toStatus] || item.toStatus}` : '',
    }))
    return Object.assign({}, issue, {
      typeLabel: TYPE_LABELS[issue.issueType] || issue.issueType,
      priorityLabel: PRIORITY_LABELS[issue.priority] || issue.priority,
      statusLabel: STATUS_LABELS[issue.status] || issue.status,
      creatorName: issue.creator ? issue.creator.displayName : '—',
      suggestedAssigneeName: issue.suggestedAssignee ? issue.suggestedAssignee.displayName : '未建议',
      assigneeName: issue.assignee ? issue.assignee.displayName : '待分配',
      dueDateText: issue.dueDate || '未设置',
      createdAtText: dateTimeText(issue.createdAt),
      updatedAtText: dateTimeText(issue.updatedAt),
      locationText: issue.location || '未填写',
      attachments,
      timeline,
    })
  },

  openProject() {
    if (this.data.issue && this.data.issue.project) wx.navigateTo({ url: `/pages/project/detail/index?id=${this.data.issue.project.id}` })
  },

  openAttachment(event) {
    const attachmentId = Number(event.currentTarget.dataset.id)
    const item = this.data.issue.attachments.find((candidate) => candidate.id === attachmentId)
    if (!item || this.data.downloadingId) return
    this.setData({ downloadingId: item.id })
    const path = item.previewable ? item.previewUrl : item.downloadUrl
    attachmentApi.download(path).then((filePath) => {
      if (item.previewable) {
        wx.previewImage({ current: filePath, urls: [filePath], fail: () => wx.showToast({ title: '图片预览失败，请重试', icon: 'none' }) })
        return
      }
      wx.openDocument({
        filePath,
        showMenu: true,
        fail: () => wx.showModal({ title: '文件已下载', content: '当前文件类型无法在小程序内打开，可使用右上角菜单或其他应用查看。', showCancel: false }),
      })
    }).catch((error) => wx.showToast({ title: error.message || '附件打开失败', icon: 'none' }))
      .finally(() => this.setData({ downloadingId: null }))
  },

  showUnavailable() { wx.showToast({ title: '分配与整改流程将在后续章节开放', icon: 'none' }) },
})