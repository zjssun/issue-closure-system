const { request } = require('../utils/request')

function listMine(data = {}) {
  return request({ path: '/api/rectifications/mine', data })
}

module.exports = { listMine }