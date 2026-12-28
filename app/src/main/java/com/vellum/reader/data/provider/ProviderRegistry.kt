package com.vellum.reader.data.provider

/** Holds every registered provider. Adding a connector is one register() call. */
class ProviderRegistry(initial: List<BookProvider> = emptyList()) {
    private val providers = LinkedHashMap<String, BookProvider>()

    init {
        initial.forEach(::register)
    }

    fun register(provider: BookProvider) {
        providers[provider.id] = provider
    }

    fun get(id: String): BookProvider? = providers[id]

    fun all(): List<BookProvider> = providers.values.toList()

    fun ids(): List<String> = providers.keys.toList()
}
