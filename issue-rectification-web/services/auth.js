const { request } = require('../utils/request')

function publicConfig() { return request({ path: '/api/public/config', suppressUnauthorizedRedirect: true }) }
function sendEmailCode(email) { return request({ path: '/api/auth/email-codes', method: 'POST', data: { email }, suppressUnauthorizedRedirect: true }) }
function register(data) { return request({ path: '/api/auth/register', method: 'POST', data, suppressUnauthorizedRedirect: true }) }
function login(identifier, password) { return request({ path: '/api/auth/login', method: 'POST', data: { identifier, password }, suppressUnauthorizedRedirect: true }) }
function logout() { return request({ path: '/api/auth/logout', method: 'POST' }) }
function me() { return request({ path: '/api/auth/me' }) }

module.exports = { publicConfig, sendEmailCode, register, login, logout, me }
