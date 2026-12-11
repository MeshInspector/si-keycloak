<#ftl output_format="plainText">
<#import "brand.ftl" as brand>
${msg("siEmailVerificationHeading")}

<#if siInvitedAccountName??>${msg("siEmailVerificationInvitedLead", siInvitedAccountName, brand.brandName)}<#else>${msg("siEmailVerificationLead")}</#if>

${link}

${msg("siEmailLinkValidity", linkExpirationFormatter(linkExpiration))}

${msg("siEmailVerificationIgnore", brand.brandName)}

${msg("siEmailContact")} ${brand.supportEmail}.

${msg("siEmailSignature", brand.brandName)}
