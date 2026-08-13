const { request } = require('../utils/request')

function listProjects({ keyword = '', page = 1, pageSize = 10 } = {}) {
  return request({ path: '/api/projects', data: { keyword, page, pageSize } })
}

function createProject(data) {
  return request({ path: '/api/projects', method: 'POST', data })
}

function getProject(projectId) {
  return request({ path: `/api/projects/${projectId}` })
}

function updateProject(projectId, data) {
  return request({ path: `/api/projects/${projectId}`, method: 'PUT', data })
}

function deleteProject(projectId) {
  return request({ path: `/api/projects/${projectId}`, method: 'DELETE' })
}

function listMembers(projectId) {
  return request({ path: `/api/projects/${projectId}/members` })
}

function findMemberCandidates(projectId, identifier) {
  return request({ path: `/api/projects/${projectId}/member-candidates`, data: { identifier } })
}

function addMember(projectId, userId) {
  return request({ path: `/api/projects/${projectId}/members`, method: 'POST', data: { userId } })
}

function updateMemberRole(projectId, userId, projectRole) {
  return request({
    path: `/api/projects/${projectId}/members/${userId}/role`,
    method: 'PUT',
    data: { projectRole },
  })
}

function removeMember(projectId, userId) {
  return request({ path: `/api/projects/${projectId}/members/${userId}`, method: 'DELETE' })
}

module.exports = {
  listProjects,
  createProject,
  getProject,
  updateProject,
  deleteProject,
  listMembers,
  findMemberCandidates,
  addMember,
  updateMemberRole,
  removeMember,
}