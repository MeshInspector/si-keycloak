package io.smileinspector.keycloak.integration.backend

import org.keycloak.provider.Provider
import org.keycloak.provider.ProviderFactory
import org.keycloak.provider.Spi

class BackendApiSpi : Spi {

    override fun isInternal(): Boolean = false

    override fun getName(): String = "si-backend-api"

    override fun getProviderClass(): Class<out Provider> = BackendApiProvider::class.java

    @Suppress("UNCHECKED_CAST")
    override fun getProviderFactoryClass(): Class<out ProviderFactory<*>> =
        BackendApiProviderFactory::class.java
}
