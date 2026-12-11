<#import "template.ftl" as layout>
<@layout.registrationLayout displayMessage=false; section>

    <#if section = "header">
        <#if desktopError??>
            ${msg("desktopLaunchFailedTitle")}
        <#else>
            ${msg("desktopLaunchTitle")}
        </#if>
    <#elseif section = "form">
        <div class="si-desktop-launch">
        <#if desktopError??>
            <p class="si-desktop-error">${kcSanitize(desktopError)?no_esc}</p>
            <#if webAppUrl??>
                <a class="${properties.kcButtonClass!} ${properties.kcButtonPrimaryClass!} ${properties.kcButtonBlockClass!} ${properties.kcButtonLargeClass!}"
                   href="${webAppUrl}">${msg("desktopLaunchContinueWeb")}</a>
            </#if>
            <div class="si-desktop-actions">
                <a class="${properties.kcButtonClass!} pf-m-link si-desktop-logout"
                   href="${logoutUrl}">${msg("desktopLaunchLogout")}</a>
            </div>
        <#else>
            <#if userEmail??>
                <p>${msg("desktopLaunchSignedInAs", userEmail)}</p>
            </#if>
            <a id="si-desktop-launch"
               class="${properties.kcButtonClass!} ${properties.kcButtonPrimaryClass!} ${properties.kcButtonBlockClass!} ${properties.kcButtonLargeClass!}"
               href="${deepLink}">${msg("desktopLaunchOpen")}</a>
            <p>${msg("desktopLaunchHint")}</p>
            <div class="si-desktop-actions">
                <#if webAppUrl??>
                    <a class="${properties.kcButtonClass!} ${properties.kcButtonSecondaryClass!}"
                       href="${webAppUrl}">${msg("desktopLaunchContinueWeb")}</a>
                </#if>
                <a class="${properties.kcButtonClass!} pf-m-link si-desktop-logout"
                   href="${logoutUrl}">${msg("desktopLaunchLogout")}</a>
            </div>
            <script>
                setTimeout(function () {
                    window.location.href = document.getElementById('si-desktop-launch').href;
                }, 300);
            </script>
        </#if>
        </div>
    </#if>

</@layout.registrationLayout>
