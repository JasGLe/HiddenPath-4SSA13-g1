namespace NotificationService.Exceptions;

/// <summary>Business error mapped to an HTTP status by <see cref="ApiExceptionHandler"/>.</summary>
public abstract class ApiException : Exception
{
    protected ApiException(int statusCode, string title, string message)
        : base(message)
    {
        StatusCode = statusCode;
        Title = title;
    }

    public int StatusCode { get; }
    public string Title { get; }
}

public class BadRequestException(string message)
    : ApiException(StatusCodes.Status400BadRequest, "Bad Request", message);

public class UnauthorizedException(string message)
    : ApiException(StatusCodes.Status401Unauthorized, "Unauthorized", message);

public class NotFoundException(string message)
    : ApiException(StatusCodes.Status404NotFound, "Not Found", message);

public class ConflictException(string message)
    : ApiException(StatusCodes.Status409Conflict, "Conflict", message);

public class ServiceUnavailableException(string message)
    : ApiException(StatusCodes.Status503ServiceUnavailable, "Service Unavailable", message);
