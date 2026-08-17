const issueApi = require('../../../services/issue')
const acceptanceApi = require('../../../services/acceptance')
const attachmentApi = require('../../../services/attachment')
const authStore = require('../../../stores/auth')

function uuidV4() { const b = Array.from({ length: 16 }, () => Math.floor(Math.random() * 256)); b[6] = (b[6] & 15) | 64; b[8] = (b[8] & 63) | 128; const h = b.map((v) => v.toString(16).padStart(2, '0')).join(''); return `${h.slice(0,8)}-${h.slice(8,12)}-${h.slice(12,16)}-${h.slice(16,20)}-${h.slice(20)}` }
function dateTimeText(value) { return value ? value.replace('T', ' ').slice(0, 16) : '—' }
function dateRangeText(startDate, endDate) { return (!startDate && !endDate) ? '未设置' : `${startDate || '未设置'} 至 ${endDate || '未设置'}` }
function fileSizeText(size) { if (size >= 1048576) return `${(size / 1048576).toFixed(size >= 10485760 ? 0 : 1)} MB`; if (size >= 1024) return `${(size / 1024).toFixed(1)} KB`; return `${size || 0} B` }

Page({
  data: { issueId: null, issue: null, latestSubmit: null, loading: true, failed: false, submitting: false, result: 'APPROVE', comment: '', downloadingId: null },
  onLoad(options) {
    const issueId = Number(options.issueId || options.id)
    if (!Number.isInteger(issueId) || issueId <= 0) { wx.showToast({ title: '问题参数不正确', icon: 'none' }); this.goBack(); return }
    this.clientActionId = uuidV4()
    this.setData({ issueId })
    this.loadIssue()
  },
  goBack() { if (getCurrentPages().length > 1) return wx.navigateBack({ delta: 1 }); wx.reLaunch({ url: `/pages/issue/detail/index?id=${this.data.issueId}` }) },
  retry() { this.loadIssue() },
  loadIssue() {
    this.setData({ loading: true, failed: false })
    return authStore.requireLogin().then((user) => user && issueApi.getIssue(this.data.issueId)).then((issue) => {
      if (!issue) return
      const available = issue.availableActions || []
      if (!available.includes('APPROVE') && !available.includes('REJECT')) {
        wx.showModal({ title: '无法验收', content: issue.status === 'CLOSED' ? '该问题已经关闭。' : '该问题当前不可验收，可能已被其他负责人处理。', showCancel: false, success: () => this.goBack() })
        return
      }
      const submits = (issue.timeline || []).filter((item) => item.actionType === 'SUBMIT')
      submits.sort((a, b) => String(a.createdAt || '').localeCompare(String(b.createdAt || '')) || Number(a.id || 0) - Number(b.id || 0))
      const latest = submits.length ? submits[submits.length - 1] : null
      this.setData({
        issue: Object.assign({}, issue, {
          assigneeName: issue.assignee ? issue.assignee.displayName : '未分配',
          rectificationPeriodText: dateRangeText(issue.rectificationStartDate, issue.dueDate),
        }),
        latestSubmit: latest ? Object.assign({}, latest, {
          operatorName: latest.operator ? latest.operator.displayName : '系统用户',
          createdAtText: dateTimeText(latest.createdAt),
          roundText: latest.roundNo ? `第 ${latest.roundNo} 次整改提交` : '整改提交',
          attachments: (latest.attachments || []).map((item) => Object.assign({}, item, { sizeText: fileSizeText(item.fileSize) })),
        }) : null,
      })
    }).catch((error) => {
      this.setData({ failed: true, issue: null, latestSubmit: null })
      wx.showToast({ title: error.message || '验收信息加载失败', icon: 'none' })
    }).finally(() => this.setData({ loading: false }))
  },
  selectResult(event) { if (!this.data.submitting) this.setData({ result: event.currentTarget.dataset.result }) },
  onComment(event) { this.setData({ comment: event.detail.value }) },
  openAttachment(event) {
    const attachmentId = Number(event.currentTarget.dataset.id)
    const previewable = event.currentTarget.dataset.preview === true || event.currentTarget.dataset.preview === 'true'
    if (!attachmentId || this.data.downloadingId) return
    this.setData({ downloadingId: attachmentId })
    const path = previewable ? `/api/attachments/${attachmentId}/preview` : `/api/attachments/${attachmentId}/download`
    attachmentApi.download(path).then((filePath) => {
      if (previewable) return wx.previewImage({ current: filePath, urls: [filePath] })
      wx.openDocument({ filePath, showMenu: true, fail: () => wx.showModal({ title: '文件已下载', content: '当前文件类型无法在小程序内打开。', showCancel: false }) })
    }).catch((error) => wx.showToast({ title: error.message || '附件打开失败', icon: 'none' })).finally(() => this.setData({ downloadingId: null }))
  },
  submit() {
    const { issue, result } = this.data
    const comment = this.data.comment.trim()
    if (!issue || this.data.submitting) return
    if (result === 'REJECT' && !comment) return wx.showToast({ title: '请输入退回原因', icon: 'none' })
    const action = result === 'APPROVE' ? acceptanceApi.approve : acceptanceApi.reject
    const successText = result === 'APPROVE' ? '验收通过，问题已关闭' : '已退回继续整改'
    this.setData({ submitting: true })
    action(this.data.issueId, { clientActionId: this.clientActionId, comment, version: issue.version }).then(() => {
      wx.showToast({ title: successText, icon: 'success', duration: 1500 })
      setTimeout(() => this.goBack(), 500)
    }).catch((error) => {
      if (error.statusCode === 409) {
        wx.showModal({ title: '问题状态已变化', content: error.message || '问题已被其他负责人处理或更新，请重新加载后再操作。', confirmText: '重新加载', success: (resultValue) => {
          if (resultValue.confirm) { this.clientActionId = uuidV4(); this.loadIssue() }
        } })
      } else wx.showToast({ title: error.message || '验收操作失败', icon: 'none' })
    }).finally(() => this.setData({ submitting: false }))
  },
})
