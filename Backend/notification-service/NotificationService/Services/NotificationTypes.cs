namespace NotificationService.Services;

/// <summary>Notification types with business rules in this service.</summary>
public static class NotificationTypes
{
    public const string ReviewReceived = "REVIEW_RECEIVED";
    public const string TrustLevelChanged = "TRUST_LEVEL_CHANGED";
    public const string AccountStatusChanged = "ACCOUNT_STATUS_CHANGED";
    public const string ReputationDigest = "REPUTATION_DIGEST";
}
