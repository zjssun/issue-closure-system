const STORAGE_KEY_PREFIX = 'issue_rectification_recent_project_'

function storageKey(userId) {
  return `${STORAGE_KEY_PREFIX}${userId}`
}

function saveRecentProject(project, userId, accessedAt = Date.now()) {
  if (!project || !project.id || !userId) return
  const managerNames = Array.isArray(project.managerNames) ? project.managerNames : []
  const recentProject = {
    id: project.id,
    name: project.name || '未命名项目',
    code: project.code || '',
    description: project.description || '',
    status: project.status || 'ACTIVE',
    currentUserRole: project.currentUserRole || 'MEMBER',
    managerNames,
    memberCount: Number(project.memberCount) || 0,
    accessedAt,
  }
  wx.setStorageSync(storageKey(userId), recentProject)
  return recentProject
}

function getRecentProject(userId) {
  if (!userId) return null
  const project = wx.getStorageSync(storageKey(userId))
  return project && project.id ? project : null
}

function removeRecentProject(userId, projectId) {
  if (!userId) return
  const recentProject = getRecentProject(userId)
  if (!projectId || (recentProject && Number(recentProject.id) === Number(projectId))) {
    wx.removeStorageSync(storageKey(userId))
  }
}

function formatAccessTime(timestamp) {
  const value = Number(timestamp)
  if (!value) return '最近访问'
  const now = new Date()
  const accessedAt = new Date(value)
  const diff = now.getTime() - accessedAt.getTime()
  if (diff >= 0 && diff < 60 * 1000) return '刚刚访问'
  if (diff >= 0 && diff < 60 * 60 * 1000) return `${Math.max(1, Math.floor(diff / 60000))} 分钟前访问`

  const timeText = `${pad(accessedAt.getHours())}:${pad(accessedAt.getMinutes())}`
  if (isSameDay(now, accessedAt)) return `今天 ${timeText} 访问`

  const yesterday = new Date(now.getFullYear(), now.getMonth(), now.getDate() - 1)
  if (isSameDay(yesterday, accessedAt)) return `昨天 ${timeText} 访问`
  return `${accessedAt.getMonth() + 1}月${accessedAt.getDate()}日访问`
}

function isSameDay(left, right) {
  return left.getFullYear() === right.getFullYear()
    && left.getMonth() === right.getMonth()
    && left.getDate() === right.getDate()
}

function pad(value) {
  return String(value).padStart(2, '0')
}

module.exports = { saveRecentProject, getRecentProject, removeRecentProject, formatAccessTime }
