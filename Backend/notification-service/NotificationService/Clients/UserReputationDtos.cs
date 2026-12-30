namespace NotificationService.Clients;

/// <summary>Subset of user-reputation's UserResponse (GET /api/users/{id}).</summary>
public class UserProfileDto
{
    public Guid Id { get; set; }
    public string? FirstName { get; set; }
    public string? LastName { get; set; }
    public string? Status { get; set; }
    public string? TrustLevel { get; set; }
}

/// <summary>user-reputation's ReputationResponse (GET /api/users/{id}/reputation).</summary>
public class ReputationDto
{
    public Guid GuideId { get; set; }
    public double AverageRating { get; set; }
    public long TotalReviews { get; set; }
    public Dictionary<int, long> Distribution { get; set; } = new();
    public DetailedRatingsDto? Details { get; set; }
}

/// <summary>Average of each optional detailed rating; null when no review has it.</summary>
public class DetailedRatingsDto
{
    public double? Communication { get; set; }
    public double? Safety { get; set; }
    public double? Authenticity { get; set; }
}
