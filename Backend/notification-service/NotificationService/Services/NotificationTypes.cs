namespace NotificationService.Services;

/// <summary>Notification types with business rules in this service.</summary>
public static class NotificationTypes
{
    public const string ReviewReceived = "REVIEW_RECEIVED";
    public const string TrustLevelChanged = "TRUST_LEVEL_CHANGED";
    public const string AccountStatusChanged = "ACCOUNT_STATUS_CHANGED";
    public const string AppealDecided = "APPEAL_DECIDED";
    public const string ReputationDigest = "REPUTATION_DIGEST";

    // experience-service events (hiddenpath.events, experience.*.v1)
    public const string ExperienceSubmitted = "EXPERIENCE_SUBMITTED";
    public const string ExperiencePublished = "EXPERIENCE_PUBLISHED";
    public const string ExperienceRejected = "EXPERIENCE_REJECTED";
    public const string ExperienceUnpublished = "EXPERIENCE_UNPUBLISHED";
    public const string ExperienceArchived = "EXPERIENCE_ARCHIVED";
    public const string ExperienceDeleted = "EXPERIENCE_DELETED";

    // async #3: daily reminder of rejected experiences not corrected
    public const string RejectedReminder = "EXPERIENCE_REJECTED_REMINDER";
}
