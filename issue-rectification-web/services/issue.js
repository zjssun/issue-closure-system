const { request } = require('../utils/request')

function getOptions() {
  return request({ path: '/api/issues/options' })
}

function createIssue(data) {
  return request({ path: '/api/issues', method: 'POST', data })
}

function listIssues(data = {}) {
  return request({ path: '/api/issues', data })
}

function getIssue(issueId) {
  return request({ path: `/api/issues/${issueId}` })
}

module.exports = { getOptions, createIssue, listIssues, getIssue }