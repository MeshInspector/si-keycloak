<#ftl output_format="plainText">
<#import "brand.ftl" as brand>
<#assign requiredActionsText><#if requiredActions??><#list requiredActions><#items as reqActionItem>${msg("requiredAction.${reqActionItem}")}<#sep>, </#items></#list></#if></#assign>
<#if requiredActions?? && requiredActions?size == 1 && requiredActions[0] == "UPDATE_PASSWORD">
<#include "password-reset-body.ftl">
<#else>
${msg("siExecuteActionsHeading")}

${msg("siExecuteActionsLead", brand.brandName, requiredActionsText)}

${link}

${msg("siEmailLinkValidity", linkExpirationFormatter(linkExpiration))}

${msg("siExecuteActionsIgnore")}

${msg("siEmailContact")} ${brand.supportEmail}.

${msg("siEmailSignature", brand.brandName)}
</#if>
