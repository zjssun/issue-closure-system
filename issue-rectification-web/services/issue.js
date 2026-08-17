const { request } = require('../utils/request')

function getOptions() { return request({ path: '/api/issues/options' }) }
function createIssue(data) { return request({ path: '/api/issues', method: 'POST', data }) }
function listIssues(data = {}) { return request({ path: '/api/issues', data }) }
function getIssue(issueId) { return request({ path: `/api/issues/${issueId}` }) }
function getTimeline(issueId) { return request({ path: `/api/issues/${issueId}/timeline` }) }
function getAssigneeOptions(issueId) { return request({ path: `/api/issues/${issueId}/assignee-options` }) }
function assignIssue(issueId, data) { return request({ path: `/api/issues/${issueId}/assign`, method: 'POST', data }) }
function startRectification(issueId, data) { return request({ path: `/api/issues/${issueId}/start`, method: 'POST', data }) }
function submitRectification(issueId, data) { return request({ path: `/api/issues/${issueId}/submit`, method: 'POST', data }) }

module.exports = { getOptions, createIssue, listIssues, getIssue, getTimeline, getAssigneeOptions, assignIssue, startRectification, submitRectification }