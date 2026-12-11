<#assign siMedia = "https://smileinspector.io/media/email/2026-09">
<#assign miMedia = "https://meshinspector.com/wp-content/uploads/2026/07">
<#assign poppins = "Poppins,Arial,Helvetica,sans-serif">
<#assign inter = "Inter,Arial,Helvetica,sans-serif">

<#assign brands = {
  "si": {
    "name": "SmileInspector",
    "pageBg": "#eef0f5",
    "logo": siMedia + "/logo.png", "logoWidth": "130", "logoHeight": "29",
    "headerAlign": "center", "headerPadding": "28px 24px 32px 24px",
    "headingStyle": "font-family:${poppins};font-size:30px;line-height:34px;font-weight:600;color:#181a1d",
    "font": poppins, "text": "#181a1d", "muted": "#464749", "link": "#181a1d",
    "cardBorder": "#dbdde5",
    "button": "#1c9c01", "buttonPadding": "14px 32px",
    "buttonStyle": "font-family:${poppins};font-size:18px;font-weight:600;line-height:24px;color:#fcfcfc",
    "footerBg": "#eef0f5", "footerPadding": "40px 24px", "footerFont": poppins, "footerText": "#464749",
    "support": "support@smileinspector.io",
    "help": "",
    "license": "https://smileinspector.io/license/",
    "socials": [
      {"name": "Facebook", "href": "https://www.facebook.com/SmileInspector", "icon": siMedia + "/social-facebook.png"},
      {"name": "YouTube", "href": "https://www.youtube.com/@smileinspector", "icon": siMedia + "/social-youtube.png"},
      {"name": "Instagram", "href": "https://www.instagram.com/SmileInspector/", "icon": siMedia + "/social-instagram.png"},
      {"name": "LinkedIn", "href": "https://www.linkedin.com/company/smileinspector/", "icon": siMedia + "/social-linkedin.png"}
    ]
  },
  "mi": {
    "name": "MeshInspector",
    "pageBg": "#c9cdd6",
    "logo": miMedia + "/mi-brand-assets-20260715-42b82b.png", "logoWidth": "114", "logoHeight": "30",
    "headerAlign": "left", "headerPadding": "24px 24px 38px 24px",
    "headingStyle": "font-family:${poppins};font-size:32px;line-height:34px;letter-spacing:-1.28px;color:#333333",
    "font": inter, "text": "#424850", "muted": "#646464", "link": "#2961d1",
    "cardBorder": "#d4dff6",
    "button": "#2961d1", "buttonPadding": "14px 32px",
    "buttonStyle": "font-family:${inter};font-size:18px;font-weight:500;line-height:24px;color:#ffffff",
    "footerBg": "#fdfeff", "footerPadding": "24px", "footerFont": poppins, "footerText": "#646464",
    "support": "support@meshinspector.com",
    "help": "https://meshinspector.com/help/en/collections/7161598-can-t-log-in-please-help",
    "license": "https://meshinspector.com/license/",
    "socials": [
      {"name": "Facebook", "href": "https://www.facebook.com/MeshInspector/", "icon": miMedia + "/mi-brand-assets-20260714-e23676.png"},
      {"name": "YouTube", "href": "https://www.youtube.com/@meshinspector", "icon": miMedia + "/mi-brand-assets-20260714-b961f1.png"},
      {"name": "Instagram", "href": "https://www.instagram.com/meshinspector/", "icon": miMedia + "/mi-brand-assets-20260714-97b13b.png"},
      {"name": "LinkedIn", "href": "https://www.linkedin.com/company/meshinspector/", "icon": miMedia + "/mi-brand-assets-20260714-b71abe.png"},
      {"name": "GitHub", "href": "https://github.com/MeshInspector", "icon": miMedia + "/mi-brand-assets-20260714-a5fb87.png"}
    ]
  }
}>
<#assign b = brands[(siMeshInspector!false)?then("mi", "si")]>
<#assign brandName = b.name>
<#assign brandKey = b.name>

<#macro emailLayout title preheader>
<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta http-equiv="X-UA-Compatible" content="IE=edge">
<meta name="format-detection" content="telephone=no,date=no,address=no,email=no">
<meta name="color-scheme" content="light only">
<meta name="supported-color-schemes" content="light only">
<title>${title}</title>
<!--[if gte mso 9]><xml><o:OfficeDocumentSettings><o:PixelsPerInch>96</o:PixelsPerInch></o:OfficeDocumentSettings></xml><![endif]-->
<style>table,td{mso-table-lspace:0;mso-table-rspace:0;border-collapse:collapse}img{border:0;outline:0;line-height:100%;-ms-interpolation-mode:bicubic}.ExternalClass{width:100%}.ExternalClass,.ExternalClass p,.ExternalClass td,.ExternalClass div,.ExternalClass span,.ExternalClass font{line-height:100%}a[x-apple-data-detectors]{color:inherit!important;text-decoration:none!important;font-size:inherit!important;font-family:inherit!important;font-weight:inherit!important;line-height:inherit!important}@media only screen and (max-width:620px){.em-container{width:100%!important;max-width:100%!important}.em-pad{padding-left:24px!important;padding-right:24px!important}}</style>
</head>
<body style="margin:0;padding:0;background-color:${b.pageBg}">
<div style="display:none;font-size:0;line-height:0;max-height:0;max-width:0;opacity:0;overflow:hidden;mso-hide:all">${preheader}</div>
<table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="background-color:${b.pageBg}">
<tr>
<td align="center">
<table role="presentation" class="em-container" width="600" cellpadding="0" cellspacing="0" border="0" style="width:600px;max-width:600px">
<tr>
<td align="${b.headerAlign}" style="padding:${b.headerPadding}">
<img src="${b.logo}" width="${b.logoWidth}" height="${b.logoHeight}" alt="${b.name}" style="display:block;border:0<#if b.headerAlign == "center">;margin:0 auto</#if>">
</td>
</tr>
<#nested>
<tr>
<td style="background-color:${b.footerBg};padding:${b.footerPadding}">
<table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0">
<tr>
<td width="50%" valign="middle">
<img src="${b.logo}" width="${b.logoWidth}" height="${b.logoHeight}" alt="${b.name}" style="display:block;border:0">
</td>
<td width="50%" valign="top">
<table role="presentation" cellpadding="0" cellspacing="0" border="0">
<tr>
<#list b.socials as social>
<td><a href="${social.href}"><img src="${social.icon}" width="24" height="24" alt="${social.name}" style="display:block;border:0"></a></td>
<#sep><td width="16">&nbsp;</td></#sep>
</#list>
</tr>
</table>
<p style="margin:12px 0 0 0;font-family:${b.footerFont};font-size:12px;line-height:16px;color:${b.footerText}">AMV Consulting LLC &bull; 19125 North Creek Parkway Suite 120 &bull; Bothell, WA 98011 &bull; USA</p>
</td>
</tr>
</table>
</td>
</tr>
</table>
</td>
</tr>
</table>
</body>
</html>
</#macro>

<#macro heading>
<tr>
<td align="center" class="em-pad" style="padding:0 48px 20px 48px;${b.headingStyle}"><#nested></td>
</tr>
</#macro>

<#macro lead>
<tr>
<td align="center" class="em-pad" style="padding:0 48px 24px 48px;font-family:${b.font};font-size:16px;line-height:22px;color:${b.text}"><#nested></td>
</tr>
</#macro>

<#macro button href label>
<tr>
<td style="padding:0 24px 24px 24px">
<table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="border:1px solid ${b.cardBorder};border-radius:12px;background-color:#ffffff">
<tr>
<td align="center" style="padding:28px 24px">
<table role="presentation" cellpadding="0" cellspacing="0" border="0" align="center">
<tr>
<td align="center" bgcolor="${b.button}" style="background-color:${b.button};border-radius:8px;padding:${b.buttonPadding};mso-padding-alt:${b.buttonPadding}">
<a href="${href}" style="display:block;${b.buttonStyle};text-decoration:none">${label}</a>
</td>
</tr>
</table>
</td>
</tr>
</table>
</td>
</tr>
</#macro>

<#macro note>
<tr>
<td align="center" class="em-pad" style="padding:0 48px 14px 48px;font-family:${b.font};font-size:14px;line-height:20px;color:${b.muted}"><#nested></td>
</tr>
</#macro>

<#macro text>
<tr>
<td align="center" class="em-pad" style="padding:0 48px 24px 48px;font-family:${b.font};font-size:14px;line-height:20px;color:${b.text}"><#nested></td>
</tr>
</#macro>

<#macro support trouble>
<tr>
<td align="center" class="em-pad" style="padding:0 48px 32px 48px;font-family:${b.font};font-size:14px;line-height:22px;color:${b.text}">${trouble}<#if b.help?has_content> ${msg("siEmailHelpRead")} <a href="${b.help}" style="color:${b.link};text-decoration:underline">${msg("siEmailHelpArticles")}</a>${msg("siEmailHelpOrContact")}</#if> <a href="mailto:${b.support}" style="color:${b.link};text-decoration:underline">${b.support}</a>.</td>
</tr>
</#macro>

<#macro license>
<tr>
<td align="center" class="em-pad" style="padding:0 48px 32px 48px;font-family:${b.font};font-size:14px;line-height:22px;color:${b.muted}">${msg("siEmailLicense")} <a href="${b.license}" style="color:${b.link};text-decoration:underline">${msg("siEmailLicenseLink")}</a>.</td>
</tr>
</#macro>

<#macro passwordReset>
<@emailLayout title=msg("siPasswordResetTitle", brandName) preheader=msg("siPasswordResetPreheader", brandName)>
<@heading>${msg("siPasswordResetHeading")}</@heading>
<@lead>${msg("siPasswordResetLead")}</@lead>
<@button href=link label=msg("siPasswordResetButton")/>
<@note>${msg("siEmailLinkValidity", linkExpirationFormatter(linkExpiration))}</@note>
<@text>${msg("siPasswordResetIgnore")}</@text>
<@support trouble=msg("siPasswordResetTrouble" + brandKey)/>
</@emailLayout>
</#macro>
