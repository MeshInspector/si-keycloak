<#ftl output_format="plainText">
<#import "brand.ftl" as brand>
${msg("siPasswordResetHeading")}

${msg("siPasswordResetLead")}

${link}

${msg("siEmailLinkValidity", linkExpirationFormatter(linkExpiration))}

${msg("siPasswordResetIgnore")}

${msg("siEmailContact")} ${brand.supportEmail}.

${msg("siEmailSignature", brand.brandName)}
