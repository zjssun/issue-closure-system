const issueApi = require('../../../services/issue')
const projectApi = require('../../../services/project')
const attachmentApi = require('../../../services/attachment')
const authStore = require('../../../stores/auth')

const MAX_FILES = 6
const MAX_FILE_SIZE = 200 * 1024 * 1024

function uuidV4() {
  const bytes = []
  for (let i = 0; i < 16; i += 1) bytes.push(Math.floor(Math.random() * 256))
  bytes[6] = (bytes[6] & 0x0f) | 0x40
  bytes[8] = (bytes[8] & 0x3f) | 0x80
  const hex = bytes.map((value) => value.toString(16).padStart(2, '0')).join('')
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`
}

function localDateText() {
  const now = new Date()
  const pad = (value) => String(value).padStart(2, '0')
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
}

function fileSizeText(size) {
  if (size >= 1024 * 1024) return `${(size / 1024 / 1024).toFixed(size >= 10 * 1024 * 1024 ? 0 : 1)} MB`
  if (size >= 1024) return `${(size / 1024).toFixed(1)} KB`
  return `${size || 0} B`
}

Page({
  data: {
    loading: true,
    failed: false,
    submitting: false,
    projectMembersLoading: false,
    today: localDateText(),
    projectOptions: [],
    typeOptions: [],
    priorityOptions: [],
    rectifierOptions: [{ id: '', label: '不指定' }],
    projectIndex: 0,
    typeIndex: 0,
    priorityIndex: 1,
    rectifierIndex: 0,
    form: { projectId: '', title: '', description: '', issueType: '', location: '', priority: 'MEDIUM', suggestedAssigneeId: '', dueDate: '' },
    errors: {},
    attachments: [],
    dirty: false,
  },

  onLoad(options) {
    const projectId = Number(options.projectId)
    this.preselectedProjectId = Number.isInteger(projectId) && projectId > 0 ? projectId : null
    this.uploadTasks = {}
    this.alertEnabled = false
    this.loadPage()
  },

  onUnload() {
    Object.keys(this.uploadTasks || {}).forEach((key) => {
      const task = this.uploadTasks[key]
      if (task && task.abort) task.abort()
    })
  },

  loadPage() {
    this.setData({ loading: true, failed: false })
    Promise.all([authStore.requireLogin(), issueApi.getOptions()]).then(([user, options]) => {
      if (!user) return
      this.currentUser = user
      this.draftKey = `issue_create_draft_${user.id}`
      const projectOptions = (options.creatableProjects || []).map((item) => ({ id: item.id, label: `${item.name}（${item.code}）`, role: item.currentUserRole }))
      const typeOptions = options.issueTypes || []
      const priorityOptions = options.priorities || []
      if (!projectOptions.length) {
        this.setData({ projectOptions, typeOptions, priorityOptions, loading: false })
        return
      }
      let restored = null
      try { restored = wx.getStorageSync(this.draftKey) || null } catch (error) { restored = null }
      const requestedId = this.preselectedProjectId
      let projectIndex = 0
      if (requestedId) {
        const index = projectOptions.findIndex((item) => item.id === requestedId)
        if (index >= 0) projectIndex = index
      } else if (restored && restored.form && restored.form.projectId) {
        const index = projectOptions.findIndex((item) => item.id === Number(restored.form.projectId))
        if (index >= 0) projectIndex = index
      }
      const selectedProject = projectOptions[projectIndex]
      const canRestore = restored && restored.form && Number(restored.form.projectId) === selectedProject.id && (!requestedId || requestedId === selectedProject.id)
      const form = canRestore ? Object.assign({}, restored.form) : {
        projectId: selectedProject.id,
        title: '', description: '', issueType: typeOptions[0] ? typeOptions[0].value : 'QUALITY',
        location: '', priority: 'MEDIUM', suggestedAssigneeId: '', dueDate: '',
      }
      const typeIndex = Math.max(0, typeOptions.findIndex((item) => item.value === form.issueType))
      const priorityIndex = Math.max(0, priorityOptions.findIndex((item) => item.value === form.priority))
      const attachments = canRestore && Array.isArray(restored.attachments)
        ? restored.attachments.filter((item) => item && item.status !== 'uploading').map((item) => Object.assign({}, item, { status: item.status === 'success' ? 'success' : 'failed', progress: item.status === 'success' ? 100 : 0 }))
        : []
      this.clientRequestId = canRestore && restored.clientRequestId ? restored.clientRequestId : uuidV4()
      this.setData({ projectOptions, typeOptions, priorityOptions, projectIndex, typeIndex, priorityIndex, form, attachments, loading: false, dirty: Boolean(canRestore) })
      this.syncLeaveAlert()
      this.loadRectifiers(selectedProject.id, form.suggestedAssigneeId)
    }).catch((error) => {
      this.setData({ loading: false, failed: true })
      if (error.statusCode !== 401) wx.showToast({ title: error.message || '登记页面加载失败', icon: 'none' })
    })
  },

  retry() { this.loadPage() },
  goBack() {
    if (getCurrentPages().length > 1) return wx.navigateBack({ delta: 1 })
    wx.reLaunch({ url: '/pages/issue/list/index' })
  },

  markDirty(callback) {
    this.setData({ dirty: true }, () => {
      this.syncLeaveAlert()
      this.saveDraft()
      if (callback) callback()
    })
  },

  syncLeaveAlert() {
    if (this.data.dirty && !this.alertEnabled && wx.enableAlertBeforeUnload) {
      this.alertEnabled = true
      wx.enableAlertBeforeUnload({ message: '当前问题尚未提交，确定离开吗？' })
    } else if (!this.data.dirty && this.alertEnabled && wx.disableAlertBeforeUnload) {
      this.alertEnabled = false
      wx.disableAlertBeforeUnload()
    }
  },

  saveDraft() {
    if (!this.draftKey || !this.data.dirty) return
    try {
      wx.setStorageSync(this.draftKey, {
        clientRequestId: this.clientRequestId,
        form: this.data.form,
        attachments: this.data.attachments,
      })
    } catch (error) { /* storage quota must not block issue creation */ }
  },

  updateErrors() {
    this.setData({ errors: this.computeErrors() })
  },

  computeErrors() {
    const form = this.data.form
    const errors = {}
    const title = form.title.trim()
    const description = form.description.trim()
    if (!form.projectId) errors.projectId = '请选择所属项目'
    if (title.length > 0 && title.length < 2) errors.title = '标题至少填写 2 个字符'
    if (form.title.length > 100) errors.title = '标题不能超过 100 个字符'
    if (description.length > 0 && description.length < 5) errors.description = '描述至少填写 5 个字符'
    if (form.description.length > 2000) errors.description = '描述不能超过 2000 个字符'
    if (form.location.length > 100) errors.location = '位置不能超过 100 个字符'
    if (form.dueDate && form.dueDate < this.data.today) errors.dueDate = '整改期限不能早于今天'
    return errors
  },

  onInput(event) {
    const field = event.currentTarget.dataset.field
    this.setData({ [`form.${field}`]: event.detail.value }, () => this.markDirty(() => this.updateErrors()))
  },

  onProjectChange(event) {
    const projectIndex = Number(event.detail.value)
    const project = this.data.projectOptions[projectIndex]
    if (!project || project.id === this.data.form.projectId) return
    this.clearAttachmentsForProjectSwitch()
    this.setData({ projectIndex, rectifierIndex: 0, rectifierOptions: [{ id: '', label: '不指定' }], 'form.projectId': project.id, 'form.suggestedAssigneeId': '' }, () => {
      this.markDirty(() => this.updateErrors())
      this.loadRectifiers(project.id)
    })
  },

  onTypeChange(event) {
    const typeIndex = Number(event.detail.value)
    this.setData({ typeIndex, 'form.issueType': this.data.typeOptions[typeIndex].value }, () => this.markDirty())
  },
  onPriorityChange(event) {
    const priorityIndex = Number(event.detail.value)
    this.setData({ priorityIndex, 'form.priority': this.data.priorityOptions[priorityIndex].value }, () => this.markDirty())
  },
  onRectifierChange(event) {
    const rectifierIndex = Number(event.detail.value)
    const selected = this.data.rectifierOptions[rectifierIndex]
    this.setData({ rectifierIndex, 'form.suggestedAssigneeId': selected && selected.id ? selected.id : '' }, () => this.markDirty())
  },
  onDueDateChange(event) {
    this.setData({ 'form.dueDate': event.detail.value }, () => this.markDirty(() => this.updateErrors()))
  },
  clearDueDate() { this.setData({ 'form.dueDate': '' }, () => this.markDirty(() => this.updateErrors())) },

  loadRectifiers(projectId, selectedId) {
    this.setData({ projectMembersLoading: true })
    projectApi.listMembers(projectId).then((members) => {
      const rectifierOptions = [{ id: '', label: '不指定' }].concat((members || []).filter((item) => item.projectRole === 'RECTIFIER').map((item) => ({
        id: item.userId,
        label: `${item.displayName || item.username}（${item.username}）`,
      })))
      const rectifierIndex = selectedId ? Math.max(0, rectifierOptions.findIndex((item) => item.id === Number(selectedId))) : 0
      this.setData({ rectifierOptions, rectifierIndex, 'form.suggestedAssigneeId': rectifierIndex > 0 ? rectifierOptions[rectifierIndex].id : '' })
    }).catch((error) => {
      this.setData({ rectifierOptions: [{ id: '', label: '不指定' }], rectifierIndex: 0, 'form.suggestedAssigneeId': '' })
      wx.showToast({ title: error.message || '整改成员加载失败', icon: 'none' })
    }).finally(() => this.setData({ projectMembersLoading: false }))
  },

  clearAttachmentsForProjectSwitch() {
    const attachments = this.data.attachments.slice()
    attachments.forEach((item) => {
      const task = this.uploadTasks[item.localId]
      if (task && task.abort) task.abort()
      if (item.id && item.status === 'success') attachmentApi.deleteTemp(item.id).catch(() => {})
      delete this.uploadTasks[item.localId]
    })
    this.setData({ attachments: [] })
  },

  chooseAttachments() {
    const remaining = MAX_FILES - this.data.attachments.length
    if (remaining <= 0) return wx.showToast({ title: '每个问题最多上传 6 个附件', icon: 'none' })
    wx.chooseMessageFile({
      count: remaining,
      type: 'all',
      success: (result) => {
        const accepted = []
        let oversized = false
        ;(result.tempFiles || []).forEach((file) => {
          if (file.size > MAX_FILE_SIZE) { oversized = true; return }
          accepted.push({ localId: `${Date.now()}_${Math.random().toString(16).slice(2)}`, name: file.name || '未命名文件', size: file.size || 0, sizeText: fileSizeText(file.size), path: file.path, status: 'waiting', progress: 0, message: '' })
        })
        if (oversized) wx.showToast({ title: '已跳过超过 200 MB 的文件', icon: 'none' })
        if (!accepted.length) return
        this.setData({ attachments: this.data.attachments.concat(accepted) }, () => {
          this.markDirty()
          accepted.forEach((item) => this.uploadAttachment(item.localId))
        })
      },
    })
  },

  updateAttachment(localId, patch, callback) {
    const attachments = this.data.attachments.map((item) => item.localId === localId ? Object.assign({}, item, patch) : item)
    this.setData({ attachments }, () => { this.saveDraft(); if (callback) callback() })
  },

  uploadAttachment(localId) {
    const item = this.data.attachments.find((candidate) => candidate.localId === localId)
    if (!item || !item.path) return wx.showToast({ title: '本地文件已失效，请删除后重新选择', icon: 'none' })
    this.updateAttachment(localId, { status: 'uploading', progress: 0, message: '' })
    const upload = attachmentApi.uploadTemp(this.data.form.projectId, item.path, (progress) => this.updateAttachment(localId, { progress }))
    this.uploadTasks[localId] = upload
    upload.then((attachment) => {
      this.updateAttachment(localId, { id: attachment.id, status: 'success', progress: 100, message: '', previewable: attachment.previewable })
    }).catch((error) => {
      this.updateAttachment(localId, { status: error.code === 'UPLOAD_ABORTED' ? 'cancelled' : 'failed', progress: 0, message: error.message || '上传失败' })
    }).finally(() => { delete this.uploadTasks[localId] })
  },

  retryAttachment(event) { this.uploadAttachment(event.currentTarget.dataset.localId) },
  cancelAttachment(event) {
    const localId = event.currentTarget.dataset.localId
    const task = this.uploadTasks[localId]
    if (task && task.abort) task.abort()
  },
  removeAttachment(event) {
    const localId = event.currentTarget.dataset.localId
    const item = this.data.attachments.find((candidate) => candidate.localId === localId)
    if (!item) return
    const task = this.uploadTasks[localId]
    if (task && task.abort) task.abort()
    const finish = () => {
      delete this.uploadTasks[localId]
      this.setData({ attachments: this.data.attachments.filter((candidate) => candidate.localId !== localId) }, () => this.markDirty())
    }
    if (item.id && item.status === 'success') {
      attachmentApi.deleteTemp(item.id).then(finish).catch((error) => wx.showToast({ title: error.message || '附件删除失败', icon: 'none' }))
    } else finish()
  },

  validateForSubmit() {
    const errors = this.computeErrors()
    const form = this.data.form
    if (!form.title.trim()) errors.title = '请输入问题标题'
    if (!form.description.trim()) errors.description = '请输入问题描述'
    if (!form.issueType) errors.issueType = '请选择问题类型'
    if (!form.priority) errors.priority = '请选择紧急程度'
    this.setData({ errors })
    const first = Object.keys(errors)[0]
    if (first) {
      wx.showToast({ title: errors[first], icon: 'none' })
      return false
    }
    if (this.data.attachments.some((item) => item.status === 'uploading' || item.status === 'waiting')) {
      wx.showToast({ title: '请等待附件上传完成', icon: 'none' }); return false
    }
    if (this.data.attachments.some((item) => item.status !== 'success')) {
      wx.showToast({ title: '请重试或删除上传失败的附件', icon: 'none' }); return false
    }
    return true
  },

  submit() {
    if (this.data.submitting || !this.validateForSubmit()) return
    const form = this.data.form
    const payload = {
      clientRequestId: this.clientRequestId,
      projectId: Number(form.projectId),
      title: form.title.trim(),
      description: form.description.trim(),
      issueType: form.issueType,
      location: form.location.trim() || null,
      priority: form.priority,
      suggestedAssigneeId: form.suggestedAssigneeId ? Number(form.suggestedAssigneeId) : null,
      dueDate: form.dueDate || null,
      attachmentIds: this.data.attachments.map((item) => item.id),
    }
    this.setData({ submitting: true })
    issueApi.createIssue(payload).then((created) => {
      try { wx.removeStorageSync(this.draftKey) } catch (error) { /* ignore */ }
      this.setData({ dirty: false })
      this.syncLeaveAlert()
      wx.showToast({ title: '登记成功', icon: 'success' })
      setTimeout(() => wx.redirectTo({ url: `/pages/issue/detail/index?id=${created.id}` }), 350)
    }).catch((error) => {
      this.saveDraft()
      wx.showToast({ title: error.message || '问题登记失败，请稍后重试', icon: 'none' })
    }).finally(() => this.setData({ submitting: false }))
  },
})