const { request } = require('../utils/request')

function getOptions() { return request({ path: '/api/dashboard/options' }) }
function getSummary(data = {}) { return request({ path: '/api/dashboard/summary', data }) }

module.exports = { getOptions, getSummary }