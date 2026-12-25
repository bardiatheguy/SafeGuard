package com.bardject.safeguard.data

class SiteMatcher(entries: Collection<String>) {
    private val domains = entries.filter { isWebsite(it) }.toSet()

    fun findAll(text: String): List<String> {
        val found = mutableListOf<String>()
        for (token in DOMAIN.findAll(text)) {
            var host = token.value
            while (true) {
                if (host in domains)
                    found.add(host)
                val dot = host.indexOf('.')
                if (dot == -1)
                    break
                host = host.substring(dot + 1)
            }
        }
        return found
    }

    fun find(text: String): String? = findAll(text).firstOrNull()

    companion object {
        private val DOMAIN = Regex("[\\p{L}\\p{N}-]+(\\.[\\p{L}\\p{N}-]+)+")
        private val URL = Regex("^([\\p{L}\\p{N}-]+(\\.[\\p{L}\\p{N}-]+)+)([/?#:].*)?$")

        fun normalize(input: String): String {
            val cleaned = clean(input)
            return URL.find(cleaned)?.groupValues?.get(1) ?: cleaned
        }

        fun clean(input: String): String =
            input.trim()
                .lowercase()
                .removePrefix("https://")
                .removePrefix("http://")
                .removePrefix("www.")
                .trimEnd('/')

        fun isWebsite(entry: String): Boolean = DOMAIN.matches(entry)
    }
}