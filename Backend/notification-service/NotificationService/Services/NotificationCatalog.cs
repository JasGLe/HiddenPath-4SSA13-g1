using NotificationService.Models;

namespace NotificationService.Services;

/// <summary>Languages in which a notification can be read.</summary>
public static class NotificationLanguages
{
    public const string French = "fr";
    public const string English = "en";
    public const string Pattern = "^(fr|en)$";

    public static readonly IReadOnlyList<string> Supported = [French, English];

    public static bool IsSupported(string? language) =>
        language is not null && Supported.Contains(language.ToLowerInvariant());

    /// <summary>
    /// First supported language among: explicit choice (?lang=), saved preference, Accept-Language
    /// header (in the order sent by the browser). French when nothing matches.
    /// </summary>
    public static string Resolve(string? requested, string? preferred, string? acceptLanguage)
    {
        if (IsSupported(requested)) return requested!.ToLowerInvariant();
        if (IsSupported(preferred)) return preferred!.ToLowerInvariant();
        return FromAcceptLanguage(acceptLanguage) ?? French;
    }

    private static string? FromAcceptLanguage(string? header)
    {
        if (string.IsNullOrWhiteSpace(header)) return null;
        return header.Split(',')
            .Select(part => part.Split(';')[0].Trim().Split('-')[0].ToLowerInvariant())
            .FirstOrDefault(IsSupported);
    }
}

/// <summary>Title and message of a notification in one language.</summary>
public sealed record NotificationText(string Title, string Message);

/// <summary>
/// Text templates of the EXPERIENCE_* notifications in French and English. The French text is the
/// one stored in MongoDB (existing contract); the same template values (Notification.Params) give
/// the English text on demand, so nothing is translated at write time and no text is duplicated.
/// </summary>
public static class NotificationCatalog
{
    public const string TitleParam = "title";
    public const string ReasonParam = "reason";
    public const string BlockingParam = "blocking";
    public const string WarningsParam = "warnings";
    public const string FirstParam = "first";

    private const string DetailedRejection = NotificationTypes.ExperienceRejected + "_DETAILED";

    private sealed record Template(string Title, string Body);

    private sealed record Wording(string Label, string LabelWithTitle, string NoReason);

    private static readonly Dictionary<string, Wording> Wordings = new()
    {
        [NotificationLanguages.French] = new Wording("Votre experience", "Votre experience « {0} »", "non precisee"),
        [NotificationLanguages.English] = new Wording("Your experience", "Your experience \"{0}\"", "not specified")
    };

    private static readonly Dictionary<string, Dictionary<string, Template>> Templates = new()
    {
        [NotificationLanguages.French] = new Dictionary<string, Template>
        {
            [NotificationTypes.ExperienceSubmitted] = new("Experience soumise",
                "{label} a ete soumise a la moderation automatique."),
            [NotificationTypes.ExperiencePublished] = new("Experience publiee",
                "{label} est publiee et visible par les voyageurs."),
            [NotificationTypes.ExperienceRejected] = new("Experience rejetee",
                "{label} a ete rejetee. Raison : {reason}. Corrigez-la puis soumettez-la a nouveau."),
            [DetailedRejection] = new("Experience rejetee",
                "{label} a ete rejetee : {blocking} point(s) bloquant(s) et {warnings} avertissement(s). "
                + "A corriger en premier : {first} Corrigez-la puis soumettez-la a nouveau."),
            [NotificationTypes.ExperienceUnpublished] = new("Experience retiree",
                "{label} n'est plus publiee (archivee)."),
            [NotificationTypes.ExperienceArchived] = new("Experience archivee",
                "{label} a ete archivee. Raison : {reason}."),
            [NotificationTypes.ExperienceDeleted] = new("Experience supprimee",
                "{label} a ete supprimee.")
        },
        [NotificationLanguages.English] = new Dictionary<string, Template>
        {
            [NotificationTypes.ExperienceSubmitted] = new("Experience submitted",
                "{label} has been submitted to automatic moderation."),
            [NotificationTypes.ExperiencePublished] = new("Experience published",
                "{label} is published and visible to travelers."),
            [NotificationTypes.ExperienceRejected] = new("Experience rejected",
                "{label} was rejected. Reason: {reason}. Fix it and submit it again."),
            [DetailedRejection] = new("Experience rejected",
                "{label} was rejected: {blocking} blocking issue(s) and {warnings} warning(s). "
                + "Fix first: {first} Fix it and submit it again."),
            [NotificationTypes.ExperienceUnpublished] = new("Experience withdrawn",
                "{label} is no longer published (archived)."),
            [NotificationTypes.ExperienceArchived] = new("Experience archived",
                "{label} was archived. Reason: {reason}."),
            [NotificationTypes.ExperienceDeleted] = new("Experience deleted",
                "{label} was deleted.")
        }
    };

    /// <summary>Text of the notification type in the language, or null when the type has no template.</summary>
    public static NotificationText? Render(string type, string language, IReadOnlyDictionary<string, string> values)
    {
        if (!Templates.TryGetValue(language, out var templates)) return null;
        var key = type == NotificationTypes.ExperienceRejected && values.ContainsKey(BlockingParam)
            ? DetailedRejection
            : type;
        if (!templates.TryGetValue(key, out var template)) return null;

        var wording = Wordings[language];
        var label = values.TryGetValue(TitleParam, out var title) && !string.IsNullOrWhiteSpace(title)
            ? string.Format(wording.LabelWithTitle, title)
            : wording.Label;
        var reason = values.TryGetValue(ReasonParam, out var given) && !string.IsNullOrWhiteSpace(given)
            ? given
            : wording.NoReason;

        var message = template.Body
            .Replace("{label}", label)
            .Replace("{reason}", reason)
            .Replace("{blocking}", values.GetValueOrDefault(BlockingParam, "0"))
            .Replace("{warnings}", values.GetValueOrDefault(WarningsParam, "0"))
            .Replace("{first}", values.GetValueOrDefault(FirstParam, string.Empty));
        return new NotificationText(template.Title, message);
    }

    /// <summary>
    /// The notification in the reader's language. French, or a notification without template values
    /// (other services, notifications stored before this feature), is returned as stored.
    /// </summary>
    public static Notification Localize(Notification notification, string language)
    {
        if (language == NotificationLanguages.French || notification.Params is null)
            return notification;
        var text = Render(notification.Type, language, notification.Params);
        return text is null ? notification : notification.WithText(text.Title, text.Message);
    }
}
