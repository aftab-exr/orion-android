package com.aaftab.orion

internal fun supportedLocales(tags: Collection<String>): String =
    listOf("en-IN", "en-US", "hi-IN", "ur-IN", "ur-PK")
        .filter { it in tags }
        .joinToString()
