const { API_BASE_URL } = require('./config')

const TOKEN_KEY = 'issue_rectification_access_token'
const USER_KEY = 'issue_rectification_current_user'

function authHeader(extra = {}) {
  const token = wx.getStorageSync(TOKEN_KEY)
  return Object.assign({}, extra, token ? { Authorization: `Bearer ${token}` } : {})
}

function normalizeError(statusCode, body, fallbackMessage) {
  return {
    statusCode,
    code: body && body.code ? body.code : 'REQUEST_FAILED',
    message: body && body.message ? body.message : fallbackMessage,
  }
}

function parseJson(value) {
  if (!value) return {}
  if (typeof value === 'object') return value
  try { return JSON.parse(value) } catch (error) { return {} }
}

function request(options) {
  const { path, method = 'GET', data, suppressUnauthorizedRedirect = false } = options
  return new Promise((resolve, reject) => {
    wx.request({
      url: `${API_BASE_URL}${path}`,
      method,
      data,
      header: authHeader({ 'content-type': 'application/json' }),
      timeout: 15000,
      success(response) {
        const body = response.data || {}
        if (response.statusCode >= 200 && response.statusCode < 300 && body.code === 'OK') {
          resolve(body.data)
          return
        }
        if (response.statusCode === 401 && !suppressUnauthorizedRedirect) clearExpiredSession()
        reject(normalizeError(response.statusCode, body, '请求失败，请稍后重试'))
      },
      fail() {
        reject({ statusCode: 0, code: 'NETWORK_ERROR', message: '网络不可用或服务暂时无法连接' })
      },
    })
  })
}

function uploadFile(options) {
  const { path, filePath, name = 'file', formData = {}, onProgress, suppressUnauthorizedRedirect = false } = options
  let task
  const promise = new Promise((resolve, reject) => {
    task = wx.uploadFile({
      url: `${API_BASE_URL}${path}`,
      filePath,
      name,
      formData,
      header: authHeader(),
      timeout: 10 * 60 * 1000,
      success(response) {
        const body = parseJson(response.data)
        if (response.statusCode >= 200 && response.statusCode < 300 && body.code === 'OK') {
          resolve(body.data)
          return
        }
        if (response.statusCode === 401 && !suppressUnauthorizedRedirect) clearExpiredSession()
        reject(normalizeError(response.statusCode, body, '附件上传失败，请稍后重试'))
      },
      fail(error) {
        const aborted = error && /abort/i.test(error.errMsg || '')
        reject({
          statusCode: 0,
          code: aborted ? 'UPLOAD_ABORTED' : 'NETWORK_ERROR',
          message: aborted ? '上传已取消' : '附件上传失败，请检查网络后重试',
        })
      },
    })
    if (typeof onProgress === 'function' && task && task.onProgressUpdate) {
      task.onProgressUpdate((progress) => onProgress(progress.progress || 0, progress))
    }
  })
  promise.abort = () => { if (task) task.abort() }
  return promise
}

function readDownloadedError(tempFilePath, callback) {
  if (!tempFilePath) {
    callback({})
    return
  }
  wx.getFileSystemManager().readFile({
    filePath: tempFilePath,
    encoding: 'utf8',
    success(result) { callback(parseJson(result.data)) },
    fail() { callback({}) },
  })
}

function downloadFile(options) {
  const { path, suppressUnauthorizedRedirect = false, fallbackMessage = '文件下载失败，请稍后重试' } = options
  return new Promise((resolve, reject) => {
    wx.downloadFile({
      url: `${API_BASE_URL}${path}`,
      header: authHeader(),
      timeout: 10 * 60 * 1000,
      success(response) {
        if (response.statusCode >= 200 && response.statusCode < 300 && response.tempFilePath) {
          resolve(response.tempFilePath)
          return
        }
        if (response.statusCode === 401 && !suppressUnauthorizedRedirect) clearExpiredSession()
        readDownloadedError(response.tempFilePath, (body) => {
          reject(normalizeError(response.statusCode, body, fallbackMessage))
        })
      },
      fail() {
        reject({ statusCode: 0, code: 'NETWORK_ERROR', message: '文件下载失败，请检查网络后重试' })
      },
    })
  })
}

function clearExpiredSession() {
  wx.removeStorageSync(TOKEN_KEY)
  wx.removeStorageSync(USER_KEY)
  const pages = getCurrentPages()
  const current = pages[pages.length - 1]
  if (!current || current.route !== 'pages/login/index') wx.reLaunch({ url: '/pages/login/index' })
}

module.exports = { request, uploadFile, downloadFile, TOKEN_KEY, USER_KEY }