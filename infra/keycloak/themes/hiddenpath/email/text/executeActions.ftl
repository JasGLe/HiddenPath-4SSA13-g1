${msg("executeActionsBody")}

<#if requiredActions??>
<#list requiredActions as reqAction>
- ${msg("requiredAction.${reqAction}")}
</#list>
</#if>

${msg("executeActionsButtonLabel")} :
${link}

${msg("executeActionsLinkExpiration", linkExpirationFormatter(linkExpiration))}
