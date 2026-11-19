package com.bardject.safeguard.data

class SiteMatcher(entries: Collection<String>) {
    private val domains: Set<String>
    private val keywords: List<String>

    init {
        val (domainEntries, keywordEntries) = entries.partition { DOMAIN.matches(it) }
        domains = domainEntries.toSet()
        keywords = keywordEntries.filter { it.isNotBlank() }
    }

    fun findAll(text: String): List<String> =
        findDomains(text) + keywords.filter { text.contains(it) }

    fun find(text: String): String? =
        findDomains(text).firstOrNull() ?: keywords.firstOrNull { text.contains(it) }

    private fun findDomains(text: String): List<String> {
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
    }
}