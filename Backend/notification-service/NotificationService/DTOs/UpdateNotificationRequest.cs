
using System.ComponentModel.DataAnnotations;

namespace NotificationService.DTOs;

public class UpdateNotificationRequest
{
    [Required]
    [RegularExpression("^[0-9a-fA-F]{8}-([0-9a-fA-F]{4}-){3}[0-9a-fA-F]{12}$", ErrorMessage = "userId must be a Keycloak user id (GUID).")]
    public string UserId { get; set; } = string.Empty;

    [Required]
    [StringLength(64, MinimumLength = 3)]
    [RegularExpression("^[A-Z_]+$", ErrorMessage = "type must be upper-case (e.g. EXPERIENCE_PUBLISHED).")]
    public string Type { get; set; } = string.Empty;

    [Required]
    [StringLength(200, MinimumLength = 1)]
    public string Title { get; set; } = string.Empty;

    [Required]
    [StringLength(2000, MinimumLength = 1)]
    public string Message { get; set; } = string.Empty;

    /// <summary>Omitted = unread (false), as before this field became nullable.</summary>
    public bool? IsRead { get; set; }
}
