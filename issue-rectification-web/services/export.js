const { downloadFile } = require('../utils/request')

function queryString(data = {}) {
  const parts = []
  Object.keys(data).forEach((key) => {
    const value = data[key]
    if (value === undefined || value === null || value === '') return
    parts.push(`${encodeURIComponent(key)}=${encodeURIComponent(value)}`)
  })
  return parts.length ? `?${parts.join('&')}` : ''
}

function downloadIssues(data) {
  return downloadFile({
    path: `/api/issues/export${queryString(data)}`,
    fallbackMessage: '问题台账下载失败，请稍后重试',
  })
}

function openWorkbook(filePath) {
  return new Promise((resolve, reject) => {
    wx.openDocument({
      filePath,
      fileType: 'xlsx',
      showMenu: true,
      success: resolve,
      fail() { reject({ code: 'OPEN_DOCUMENT_FAILED', message: '文件已下载，但打开失败，请重试' }) },
    })
  })
}

module.exports = { downloadIssues, openWorkbook }