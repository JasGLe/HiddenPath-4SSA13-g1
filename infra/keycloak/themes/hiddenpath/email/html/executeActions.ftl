<#outputformat "HTML">
<!DOCTYPE html>
<html lang="${locale!'fr'}">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <title>${msg("executeActionsSubject")}</title>
</head>
<body style="margin:0;padding:0;background:#f3f1ec;font-family:Arial,Helvetica,sans-serif;color:#2b2b2b;">
<table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background:#f3f1ec;padding:24px 0;">
  <tr>
    <td align="center">
      <!--[if mso]><table role="presentation" width="600" cellpadding="0" cellspacing="0"><tr><td><![endif]-->
      <table role="presentation" width="600" cellpadding="0" cellspacing="0" style="max-width:600px;width:100%;background:#ffffff;border-radius:8px;overflow:hidden;">
        <!-- Header -->
        <tr>
          <td style="background:#2f5d50;padding:20px 32px;color:#ffffff;font-size:22px;font-weight:bold;">
            HiddenPath
          </td>
        </tr>
        <!-- Body -->
        <tr>
          <td style="padding:32px;font-size:15px;line-height:1.6;">
            <p style="margin:0 0 16px;">Bonjour,</p>
            <p style="margin:0 0 12px;">${msg("executeActionsBody")}</p>
            <ul style="margin:0 0 16px;padding-left:20px;">
              <#if requiredActions??>
                <#list requiredActions as reqAction>
                  <li>${msg("requiredAction.${reqAction}")}</li>
                </#list>
              </#if>
            </ul>
            <p style="margin:28px 0;">
              <a href="${link}" style="display:inline-block;background:#2f5d50;color:#ffffff;text-decoration:none;padding:12px 22px;border-radius:6px;font-weight:bold;" target="_blank">
                ${msg("executeActionsButtonLabel")}
              </a>
            </p>
            <p style="margin:0 0 16px;color:#8a8a8a;font-size:13px;">${msg("executeActionsLinkExpiration", linkExpirationFormatter(linkExpiration))}</p>
            <p style="margin:0 0 4px;color:#8a8a8a;font-size:12px;word-break:break-all;">${link}</p>
          </td>
        </tr>
        <!-- Separator -->
        <tr>
          <td style="padding:0 32px;">
            <hr style="border:none;border-top:1px solid #e8e6e1;margin:0;">
          </td>
        </tr>
        <!-- Footer -->
        <tr>
          <td style="padding:16px 32px;background:#faf9f6;color:#8a8a8a;font-size:12px;">
            Cet e-mail a &eacute;t&eacute; envoy&eacute; automatiquement par HiddenPath, merci de ne pas y r&eacute;pondre.
          </td>
        </tr>
      </table>
      <!--[if mso]></td></tr></table><![endif]-->
    </td>
  </tr>
</table>
</body>
</html>
</#outputformat>
