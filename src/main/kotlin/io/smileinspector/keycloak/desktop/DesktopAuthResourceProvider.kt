package io.smileinspector.keycloak.desktop

import io.smileinspector.keycloak.config.ExtensionConfig
import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.QueryParam
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import java.net.URI
import org.jboss.logging.Logger
import org.keycloak.forms.login.LoginFormsProvider
import org.keycloak.models.KeycloakSession
import org.keycloak.services.resource.RealmResourceProvider

class DesktopAuthResourceProvider(
    private val session: KeycloakSession,
    private val config: ExtensionConfig,
) : RealmResourceProvider {

    override fun getResource(): Any = this

    override fun close() = Unit

    @GET
    @Path("sign-in")
    @Produces(MediaType.TEXT_HTML)
    fun signIn(
        @QueryParam("callback_url") callbackUrl: String?,
        @QueryParam("source") source: String?,
        @QueryParam("platform") platform: String?,
        @QueryParam("version") version: String?,
    ): Response {
        logger.debugf("desktop sign-in from source=%s platform=%s version=%s", source, platform, version)

        if (!DesktopCallbackValidator.isAllowed(callbackUrl, config.desktopCallbackSchemes)) {
            logger.warnf("rejected a desktop sign-in with callback_url=%s", callbackUrl)
            return errorPage("The application that started this sign-in is not recognised.")
        }

        val pkce = DesktopPkce.generate()
        val state = DesktopPkce.randomToken()
        session.singleUseObjects().put(
            storeKey(state),
            STATE_LIFESPAN_SECONDS,
            mapOf("callbackUrl" to callbackUrl!!, "verifier" to pkce.verifier),
        )

        val location = DesktopAuthLinks.authorizationUrl(
            baseUrl = baseUrl(),
            realm = realm(),
            clientId = CLIENT_ID,
            redirectUri = DesktopAuthLinks.redirectUri(baseUrl(), realm()),
            state = state,
            codeChallenge = pkce.challenge,
        )

        return harden(Response.status(Response.Status.FOUND).location(URI.create(location))).build()
    }

    @GET
    @Path("callback")
    @Produces(MediaType.TEXT_HTML)
    fun callback(
        @QueryParam("code") code: String?,
        @QueryParam("state") state: String?,
        @QueryParam("error") error: String?,
        @QueryParam("error_description") errorDescription: String?,
    ): Response {
        val stored = state?.let { session.singleUseObjects().remove(storeKey(it)) }
            ?: return errorPage("This sign-in link has expired. Start again from the application.")

        if (error != null) {
            return errorPage("Sign-in did not complete ($error): ${errorDescription ?: "no detail given"}")
        }
        if (code.isNullOrBlank()) {
            return errorPage("Keycloak returned no authorization code.")
        }

        val tokens = try {
            DesktopTokenExchange(config).exchange(
                tokenUrl = DesktopAuthLinks.tokenUrl(baseUrl(), realm()),
                clientId = CLIENT_ID,
                code = code,
                redirectUri = DesktopAuthLinks.redirectUri(baseUrl(), realm()),
                codeVerifier = stored.getValue("verifier"),
            )
        } catch (cause: DesktopTokenExchangeException) {
            logger.error("the desktop code exchange failed", cause)
            return errorPage("Sign-in could not be completed. Please try again.")
        }

        val deepLink = DesktopAuthLinks.deepLink(
            callbackUrl = stored.getValue("callbackUrl"),
            refreshToken = tokens.refreshToken,
            email = tokens.email,
        )

        val page = launchForm()
            .setAttribute("deepLink", deepLink)
            .setAttribute("userEmail", tokens.email)
            .createForm(LAUNCH_TEMPLATE)

        return harden(Response.fromResponse(page)).build()
    }

    private fun errorPage(text: String): Response {
        val page = launchForm()
            .setAttribute("desktopError", text)
            .createForm(LAUNCH_TEMPLATE)

        return harden(Response.fromResponse(page).status(Response.Status.BAD_REQUEST)).build()
    }

    private fun launchForm(): LoginFormsProvider {
        val form = session.getProvider(LoginFormsProvider::class.java)
            .setAttribute("logoutUrl", DesktopAuthLinks.logoutUrl(baseUrl(), realm()))
        config.webAppUrl?.let { form.setAttribute("webAppUrl", it) }
        return form
    }

    private fun harden(builder: Response.ResponseBuilder): Response.ResponseBuilder = builder
        .header("Cache-Control", "no-store")
        .header("Referrer-Policy", "no-referrer")

    private fun realm(): String = session.context.realm.name

    private fun baseUrl(): String =
        config.keycloakBaseUrl ?: session.context.uri.baseUri.toString().trimEnd('/')

    private fun storeKey(state: String): String = "desktop-auth.$state"

    companion object {

        const val CLIENT_ID = "smileinspector"

        const val LAUNCH_TEMPLATE = "desktop-launch.ftl"

        const val STATE_LIFESPAN_SECONDS = 300L

        private val logger: Logger = Logger.getLogger(DesktopAuthResourceProvider::class.java)
    }
}
