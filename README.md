# si-keycloak

Keycloak extensions for SmileInspector: authenticators, desktop app login with PKCE, registration form, SES email sender, event listener and login/email themes.

Build: `gradle shadowJar` (Gradle 8.13, JDK 21). Settings come from env vars `SI_*` (see `src/main/kotlin/io/smileinspector/keycloak/config/ExtensionConfig.kt`).

# License

The source code in this repository is licensed under the GNU General Public License v3.0 only (`GPL-3.0-only`). The full text is in [LICENSE](LICENSE).
