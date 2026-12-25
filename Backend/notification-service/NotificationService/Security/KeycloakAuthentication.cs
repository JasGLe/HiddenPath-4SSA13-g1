using System.Security.Claims;
using System.Text.Json;
using Microsoft.AspNetCore.Authentication.JwtBearer;
using Microsoft.IdentityModel.Tokens;

namespace NotificationService.Security;

/// <summary>Keycloak settings (section "Keycloak").</summary>
public class KeycloakOptions
{
    public const string SectionName = "Keycloak";

    /// <summary>Expected "iss" claim = public URL of the realm (KC_HOSTNAME), e.g. http://localhost:8180/realms/hiddenpath.</summary>
    public string Issuer { get; set; } = "http://localhost:8180/realms/hiddenpath";

    /// <summary>
    /// Where the signing keys are read. In Docker: the internal URL
    /// http://keycloak:8080/realms/hiddenpath/.well-known/openid-configuration (the issuer stays public).
    /// </summary>
    public string? MetadataAddress { get; set; }

    public bool RequireHttpsMetadata { get; set; }
}

public static class Roles
{
    public const string Admin = "admin";
    public const string Guide = "guide";
    public const string Traveler = "traveler";
    public const string AdminPolicy = "AdminOnly";
}

public static class KeycloakAuthentication
{
    /// <summary>JWT Bearer validated against Keycloak: signature, lifetime and issuer (iss).</summary>
    public static IServiceCollection AddKeycloakJwt(this IServiceCollection services, IConfiguration configuration)
    {
        var options = configuration.GetSection(KeycloakOptions.SectionName).Get<KeycloakOptions>() ?? new KeycloakOptions();

        services.AddAuthentication(JwtBearerDefaults.AuthenticationScheme)
            .AddJwtBearer(jwt =>
            {
                jwt.Authority = options.Issuer;
                jwt.MetadataAddress = options.MetadataAddress
                                      ?? options.Issuer.TrimEnd('/') + "/.well-known/openid-configuration";
                jwt.RequireHttpsMetadata = options.RequireHttpsMetadata;
                jwt.MapInboundClaims = false; // keep "sub", "realm_access"... as sent by Keycloak
                jwt.TokenValidationParameters = new TokenValidationParameters
                {
                    ValidateIssuer = true,
                    ValidIssuer = options.Issuer,
                    // Keycloak access tokens carry aud=account (or nothing) for public clients
                    ValidateAudience = false,
                    ValidateLifetime = true,
                    ValidateIssuerSigningKey = true,
                    NameClaimType = "preferred_username",
                    RoleClaimType = ClaimTypes.Role
                };
                jwt.Events = new JwtBearerEvents
                {
                    OnTokenValidated = context =>
                    {
                        if (context.Principal?.Identity is ClaimsIdentity identity)
                            AddRealmRoles(identity);
                        return Task.CompletedTask;
                    }
                };
            });

        services.AddAuthorizationBuilder()
            .AddPolicy(Roles.AdminPolicy, p => p.RequireRole(Roles.Admin))
            .SetFallbackPolicy(new Microsoft.AspNetCore.Authorization.AuthorizationPolicyBuilder()
                .RequireAuthenticatedUser().Build());
        return services;
    }

    /// <summary>Converts Keycloak realm_access.roles into .NET role claims (IsInRole / [Authorize(Roles)]).</summary>
    public static void AddRealmRoles(ClaimsIdentity identity)
    {
        var realmAccess = identity.FindFirst("realm_access")?.Value;
        if (string.IsNullOrWhiteSpace(realmAccess)) return;
        try
        {
            using var doc = JsonDocument.Parse(realmAccess);
            if (!doc.RootElement.TryGetProperty("roles", out var roles) || roles.ValueKind != JsonValueKind.Array) return;
            foreach (var role in roles.EnumerateArray())
            {
                var name = role.GetString();
                if (!string.IsNullOrWhiteSpace(name) && !identity.HasClaim(ClaimTypes.Role, name))
                    identity.AddClaim(new Claim(ClaimTypes.Role, name));
            }
        }
        catch (JsonException)
        {
            // malformed claim: no role
        }
    }
}

public static class ClaimsPrincipalExtensions
{
    /// <summary>Keycloak user id (claim sub), lower-case GUID as stored in notifications.userId.</summary>
    public static string? UserId(this ClaimsPrincipal user)
    {
        var sub = user.FindFirst("sub")?.Value ?? user.FindFirst(ClaimTypes.NameIdentifier)?.Value;
        return string.IsNullOrWhiteSpace(sub) ? null : sub.ToLowerInvariant();
    }

    public static bool IsAdmin(this ClaimsPrincipal user) => user.IsInRole(Roles.Admin);

    public static bool CanAccess(this ClaimsPrincipal user, string ownerId) =>
        user.IsAdmin() || string.Equals(user.UserId(), ownerId, StringComparison.OrdinalIgnoreCase);
}
