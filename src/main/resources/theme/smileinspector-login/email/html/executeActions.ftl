<#import "template.ftl" as layout>
<#assign brandName = layout.brandName>
<#outputformat "plainText">
<#assign requiredActionsText><#if requiredActions??><#list requiredActions><#items as reqActionItem>${msg("requiredAction.${reqActionItem}")}<#sep>, </#sep></#items></#list></#if></#assign>
</#outputformat>
<#if requiredActions?? && requiredActions?size == 1 && requiredActions[0] == "UPDATE_PASSWORD">
<@layout.passwordReset/>
<#else>
<@layout.emailLayout title=msg("siExecuteActionsTitle", brandName) preheader=msg("siExecuteActionsPreheader", brandName)>
<@layout.heading>${msg("siExecuteActionsHeading")}</@layout.heading>
<@layout.lead>${msg("siExecuteActionsLead", brandName, requiredActionsText)}</@layout.lead>
<@layout.button href=link label=msg("siExecuteActionsButton")/>
<@layout.note>${msg("siEmailLinkValidity", linkExpirationFormatter(linkExpiration))}</@layout.note>
<@layout.text>${msg("siExecuteActionsIgnore")}</@layout.text>
<@layout.support trouble=msg("siExecuteActionsTrouble" + layout.brandKey)/>
</@layout.emailLayout>
</#if>
