package issue_rectification_server.common;

public final class ErrorCode {
    private ErrorCode() { }

    public static final String VALIDATION_ERROR = "VALIDATION_ERROR";
    public static final String UNAUTHORIZED = "UNAUTHORIZED";
    public static final String FORBIDDEN = "FORBIDDEN";
    public static final String USERNAME_ALREADY_EXISTS = "USERNAME_ALREADY_EXISTS";
    public static final String EMAIL_ALREADY_EXISTS = "EMAIL_ALREADY_EXISTS";
    public static final String EMAIL_CODE_INVALID = "EMAIL_CODE_INVALID";
    public static final String EMAIL_CODE_EXPIRED = "EMAIL_CODE_EXPIRED";
    public static final String EMAIL_CODE_RATE_LIMITED = "EMAIL_CODE_RATE_LIMITED";
    public static final String REGISTRATION_RATE_LIMITED = "REGISTRATION_RATE_LIMITED";
    public static final String EMAIL_SEND_FAILED = "EMAIL_SEND_FAILED";
    public static final String REGISTRATION_DISABLED = "REGISTRATION_DISABLED";
    public static final String USER_NOT_FOUND = "USER_NOT_FOUND";
    public static final String USER_DISABLED = "USER_DISABLED";
    public static final String CURRENT_PASSWORD_INCORRECT = "CURRENT_PASSWORD_INCORRECT";
    public static final String VERIFICATION_SERVICE_UNAVAILABLE = "VERIFICATION_SERVICE_UNAVAILABLE";

    public static final String PROJECT_NOT_FOUND = "PROJECT_NOT_FOUND";
    public static final String PROJECT_CODE_ALREADY_EXISTS = "PROJECT_CODE_ALREADY_EXISTS";
    public static final String PROJECT_MEMBER_NOT_FOUND = "PROJECT_MEMBER_NOT_FOUND";
    public static final String PROJECT_MEMBER_ALREADY_EXISTS = "PROJECT_MEMBER_ALREADY_EXISTS";
    public static final String INVALID_PROJECT_ROLE = "INVALID_PROJECT_ROLE";
    public static final String LAST_PROJECT_MANAGER_REQUIRED = "LAST_PROJECT_MANAGER_REQUIRED";
    public static final String MEMBER_HAS_OPEN_ISSUES = "MEMBER_HAS_OPEN_ISSUES";
    public static final String ISSUE_NOT_FOUND = "ISSUE_NOT_FOUND";
    public static final String PROJECT_INACTIVE = "PROJECT_INACTIVE";
    public static final String INVALID_DUE_DATE = "INVALID_DUE_DATE";
    public static final String ISSUE_NUMBER_GENERATION_FAILED = "ISSUE_NUMBER_GENERATION_FAILED";
    public static final String ATTACHMENT_NOT_FOUND = "ATTACHMENT_NOT_FOUND";
    public static final String ATTACHMENT_TOO_LARGE = "ATTACHMENT_TOO_LARGE";
    public static final String TOO_MANY_ATTACHMENTS = "TOO_MANY_ATTACHMENTS";
    public static final String ATTACHMENT_NOT_AVAILABLE = "ATTACHMENT_NOT_AVAILABLE";
    public static final String ATTACHMENT_FORBIDDEN = "ATTACHMENT_FORBIDDEN";
    public static final String ATTACHMENT_STORAGE_FAILED = "ATTACHMENT_STORAGE_FAILED";
    public static final String PROJECT_HAS_ISSUES = "PROJECT_HAS_ISSUES";

    public static final String ISSUE_ACTION_NOT_ALLOWED = "ISSUE_ACTION_NOT_ALLOWED";
    public static final String ISSUE_VERSION_CONFLICT = "ISSUE_VERSION_CONFLICT";
    public static final String ISSUE_ASSIGNEE_REQUIRED = "ISSUE_ASSIGNEE_REQUIRED";
    public static final String ISSUE_ASSIGNEE_NOT_RECTIFIER = "ISSUE_ASSIGNEE_NOT_RECTIFIER";
    public static final String ISSUE_NOT_CURRENT_ASSIGNEE = "ISSUE_NOT_CURRENT_ASSIGNEE";
    public static final String INVALID_RECTIFICATION_DUE_DATE = "INVALID_RECTIFICATION_DUE_DATE";
    public static final String INVALID_RECTIFICATION_DATE_RANGE = "INVALID_RECTIFICATION_DATE_RANGE";
    public static final String RECTIFICATION_DESCRIPTION_REQUIRED = "RECTIFICATION_DESCRIPTION_REQUIRED";
    public static final String RECTIFICATION_ATTACHMENT_INVALID = "RECTIFICATION_ATTACHMENT_INVALID";
    public static final String RECTIFICATION_ATTACHMENT_LIMIT_EXCEEDED = "RECTIFICATION_ATTACHMENT_LIMIT_EXCEEDED";
    public static final String DUPLICATE_ISSUE_ACTION = "DUPLICATE_ISSUE_ACTION";
    public static final String ACCEPTANCE_COMMENT_REQUIRED = "ACCEPTANCE_COMMENT_REQUIRED";
    public static final String ACCEPTANCE_NOT_ALLOWED = "ACCEPTANCE_NOT_ALLOWED";
    public static final String ISSUE_ALREADY_CLOSED = "ISSUE_ALREADY_CLOSED";

    public static final String DASHBOARD_DATE_RANGE_INVALID = "DASHBOARD_DATE_RANGE_INVALID";
    public static final String DASHBOARD_DATE_RANGE_TOO_LARGE = "DASHBOARD_DATE_RANGE_TOO_LARGE";
    public static final String EXPORT_PROJECT_REQUIRED = "EXPORT_PROJECT_REQUIRED";
    public static final String EXPORT_ROW_LIMIT_EXCEEDED = "EXPORT_ROW_LIMIT_EXCEEDED";
    public static final String EXPORT_GENERATION_FAILED = "EXPORT_GENERATION_FAILED";
}
