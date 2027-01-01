package com.example.marketplace

/**
 * Intentionally empty default catalog: Marketplace shows only user-installed items
 * and live discovery results from supported external providers.
 */
object MarketplaceCatalog {
    val defaultMcpServers: List<McpServerConfig> = emptyList()
    val defaultSkills: List<SkillItemConfig> = emptyList()
}
