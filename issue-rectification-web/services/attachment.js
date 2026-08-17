const { request, uploadFile, downloadFile } = require('../utils/request')

function uploadTemp(projectId, filePath, onProgress) {
  return uploadFile({ path: '/api/attachments/temp', filePath, name: 'file', formData: { projectId: String(projectId) }, onProgress })
}

function uploadRectification(projectId, issueId, filePath, onProgress) {
  return uploadFile({
    path: '/api/attachments/temp', filePath, name: 'file',
    formData: { projectId: String(projectId), issueId: String(issueId), purpose: 'RECTIFICATION_SUBMIT' },
    onProgress,
  })
}

function deleteTemp(attachmentId) { return request({ path: `/api/attachments/temp/${attachmentId}`, method: 'DELETE' }) }
function download(path) { return downloadFile({ path }) }

module.exports = { uploadTemp, uploadRectification, deleteTemp, download }