const { request } = require('../utils/request')

function updateMyProfile(data) {
  return request({ path: '/api/users/me/profile', method: 'PUT', data })
}

function changeMyPassword(data) {
  return request({ path: '/api/users/me/change-password', method: 'POST', data })
}

module.exports = { updateMyProfile, changeMyPassword }
