const { request } = require('../utils/request')

function getOptions() { return request({ path: '/api/acceptances/options' }) }
function listPending(data = {}) { return request({ path: '/api/acceptances/pending', data }) }
function approve(issueId, data) { return request({ path: `/api/issues/${issueId}/approve`, method: 'POST', data }) }
function reject(issueId, data) { return request({ path: `/api/issues/${issueId}/reject`, method: 'POST', data }) }

module.exports = { getOptions, listPending, approve, reject }
