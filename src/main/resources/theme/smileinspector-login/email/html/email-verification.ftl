<#import "template.ftl" as layout>
<#assign brandName = layout.brandName>
<#assign invited = siInvitedAccountName??>
<#assign preheader = invited?then(msg("siEmailVerificationInvitedPreheader", siInvitedAccountName!"", brandName), msg("siEmailVerificationPreheader", brandName))>
<@layout.emailLayout title=msg("siEmailVerificationTitle", brandName) preheader=preheader>
<@layout.heading>${msg("siEmailVerificationHeading")}</@layout.heading>
<@layout.lead><#if invited>${msg("siEmailVerificationInvitedLead", siInvitedAccountName, brandName)}<#else>${msg("siEmailVerificationLead")}</#if></@layout.lead>
<@layout.button href=link label=msg("siEmailVerificationButton")/>
<@layout.note>${msg("siEmailLinkValidity", linkExpirationFormatter(linkExpiration))}</@layout.note>
<@layout.text>${msg("siEmailVerificationIgnore", brandName)}</@layout.text>
<@layout.support trouble=msg("siEmailVerificationTrouble" + layout.brandKey)/>
<@layout.license/>
</@layout.emailLayout>
