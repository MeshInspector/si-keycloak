<#import "template.ftl" as layout>
<#import "field.ftl" as field>
<#import "user-profile-commons.ftl" as userProfileCommons>
<#import "register-commons.ftl" as registerCommons>
<#import "password-validation.ftl" as validator>
<#import "social-providers.ftl" as identityProviders>
<@layout.registrationLayout displayMessage=messagesPerField.exists('global') displayRequiredFields=false; section>
<#-- Stock keycloak.v2 register.ftl, plus the socialProviders section it has no hook for. -->

    <#if section = "header">
        <#if messageHeader??>
            ${kcSanitize(msg("${messageHeader}"))?no_esc}
        <#elseif siInvitedEmail?? && siInvitedEmail?has_content>
            ${msg("registerTitle")}
        <#else>
            ${msg("siRegisterHeadline")}
        </#if>
    <#elseif section = "form">
        <#if !(messageHeader??) && !(siInvitedEmail?? && siInvitedEmail?has_content)>
            <p class="si-register-subtitle">${msg("siRegisterSubtitle")}</p>
        </#if>
        <#if siAccountName?? && siAccountName?has_content>
            <div id="si-invitation-banner" class="si-invitation-banner">
                ${kcSanitize(msg("siInvitedToAccount", siAccountName))?no_esc}
            </div>
        </#if>
        <form id="kc-register-form" class="${properties.kcFormClass!}" action="${url.registrationAction}" method="post" novalidate="novalidate">
            <@userProfileCommons.userProfileFormFields; callback, attribute>
                <#if callback = "afterField">
                    <#if passwordRequired?? && (attribute.name == 'username' || (attribute.name == 'email' && realm.registrationEmailAsUsername))>
                        <@field.password name="password" required=true label=msg("password") autocomplete="new-password" />
                        <@field.password name="password-confirm" required=true label=msg("passwordConfirm") autocomplete="new-password" />
                    </#if>
                </#if>
            </@userProfileCommons.userProfileFormFields>

            <#if siInvitedEmail?? && siInvitedEmail?has_content>
            <#-- readonly, not disabled: a disabled input is omitted from the POST and registration would
                 fail with an empty email. -->
                <script>
                    (function () {
                        var email = document.getElementById("email");
                        if (!email) return;
                        email.readOnly = true;
                        email.setAttribute("aria-readonly", "true");
                    })();
                </script>
            </#if>

            <@registerCommons.termsAcceptance/>

            <#if siConsentRequired!false>
                <div class="${properties.kcFormGroupClass!} si-consent">
                    <div class="${properties.kcCheckboxClass!}">
                        <input type="checkbox" id="siTermsAccepted" name="siTermsAccepted" value="on"
                               class="${properties.kcCheckboxInputClass!}"
                               <#if siTermsAccepted!false>checked</#if>
                               aria-invalid="<#if messagesPerField.existsError('siTermsAccepted')>true</#if>"/>
                        <label for="siTermsAccepted" class="${properties.kcCheckboxLabelClass!}">${kcSanitize(msg("siTermsAcceptLabel"))?no_esc}</label>
                    </div>
                    <#if messagesPerField.existsError('siTermsAccepted')>
                        <span id="input-error-si-terms-accepted" class="${properties.kcInputErrorMessageClass!}" aria-live="polite">
                            ${kcSanitize(messagesPerField.get('siTermsAccepted'))?no_esc}
                        </span>
                    </#if>
                    <div class="${properties.kcCheckboxClass!}">
                        <input type="checkbox" id="siMarketingOptIn" name="siMarketingOptIn" value="on"
                               class="${properties.kcCheckboxInputClass!}"
                               <#if siMarketingOptIn!false>checked</#if>/>
                        <label for="siMarketingOptIn" class="${properties.kcCheckboxLabelClass!}">${msg("siMarketingOptInLabel")}</label>
                    </div>
                </div>
                <script>
                    document.addEventListener("DOMContentLoaded", function () {
                        var terms = document.getElementById("siTermsAccepted");
                        var marketing = document.getElementById("siMarketingOptIn");
                        var submit = document.querySelector("#kc-form-buttons [type=submit]");
                        var social = document.querySelectorAll("#kc-social-providers a");

                        function sync() {
                            if (submit) submit.disabled = !terms.checked;
                            social.forEach(function (link) {
                                link.classList.toggle("pf-m-disabled", !terms.checked);
                                link.setAttribute("aria-disabled", String(!terms.checked));
                            });
                            var flags = terms.checked ? (marketing.checked ? "terms.marketing" : "terms") : "";
                            document.cookie = "si_signup_consent=" + flags + "; path=/realms/; samesite=lax; secure; max-age=" + (flags ? 900 : 0);
                        }

                        social.forEach(function (link) {
                            link.addEventListener("click", function (event) {
                                if (!terms.checked) event.preventDefault();
                            });
                        });
                        terms.addEventListener("change", sync);
                        marketing.addEventListener("change", sync);
                        sync();
                    });
                </script>
            </#if>

            <#if recaptchaRequired?? && (recaptchaVisible!false)>
                <div class="form-group">
                    <div class="${properties.kcInputWrapperClass!}">
                        <div class="g-recaptcha" data-size="compact" data-sitekey="${recaptchaSiteKey}" data-action="${recaptchaAction}"></div>
                    </div>
                </div>
            </#if>

            <#if recaptchaRequired?? && !(recaptchaVisible!false)>
                <script>
                    function onSubmitRecaptcha(token) {
                        document.getElementById("kc-register-form").requestSubmit();
                    }
                </script>
                <div id="kc-form-buttons" class="${properties.kcFormButtonsClass!}">
                    <button class="${properties.kcButtonClass!} ${properties.kcButtonPrimaryClass!} ${properties.kcButtonBlockClass!} ${properties.kcButtonLargeClass!} g-recaptcha"
                            data-sitekey="${recaptchaSiteKey}" data-callback="onSubmitRecaptcha" data-action="${recaptchaAction}" type="submit" id="kc-submit">
                        ${msg("doRegister")}
                    </button>
                </div>
            <#else>
                <div id="kc-form-buttons" class="${properties.kcFormButtonsClass!}">
                    <input class="${properties.kcButtonClass!} ${properties.kcButtonPrimaryClass!} ${properties.kcButtonBlockClass!} ${properties.kcButtonLargeClass!}" type="submit" value="${msg("doRegister")}"/>
                </div>
            </#if>

            <div class="${properties.kcFormGroupClass!} pf-v5-c-login__main-footer-band">
                <div id="kc-form-options" class="${properties.kcFormOptionsClass!} pf-v5-c-login__main-footer-band-item">
                    <div class="${properties.kcFormOptionsWrapperClass!}">
                        <span><a href="${url.loginUrl}">${kcSanitize(msg("backToLogin"))?no_esc}</a></span>
                    </div>
                </div>
            </div>

        </form>

        <@validator.templates/>
        <@validator.script field="password"/>
    <#elseif section = "socialProviders">
        <#if realm.password && social.providers?? && social.providers?has_content>
            <@identityProviders.show social=social/>
        </#if>
    </#if>
</@layout.registrationLayout>
