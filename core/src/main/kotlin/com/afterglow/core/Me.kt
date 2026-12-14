package com.afterglow.core

/**
 * Which sender name is the account owner. Messages carry display names only, so we take the name that
 * appears in the most chats, and prefer the profile's own name or username when it is one of the senders.
 */
object Me {
    fun detect(p: ParsedExport): String? {
        val counts = HashMap<String, Int>()
        p.threads.forEach { t -> t.participants.forEach { counts[it] = (counts[it] ?: 0) + 1 } }
        if (counts.isEmpty()) return p.profile.name ?: p.profile.username
        val known = listOfNotNull(p.profile.name, p.profile.username, p.exportOwner).map { it.trim() }
        known.firstOrNull { k -> counts.keys.any { it.equals(k, ignoreCase = true) } }?.let { k ->
            return counts.keys.first { it.equals(k, ignoreCase = true) }
        }
        return counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).first().key
    }
}
