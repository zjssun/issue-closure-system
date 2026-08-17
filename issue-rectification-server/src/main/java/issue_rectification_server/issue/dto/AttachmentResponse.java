package issue_rectification_server.issue.dto;
public record AttachmentResponse(Long id,String originalName,long fileSize,String contentType,boolean previewable,String downloadUrl,String previewUrl) { }
