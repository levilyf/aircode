package com.example.marketplace

object MarketplaceCatalog {
    val defaultMcpServers: List<McpServerConfig> = listOf(
        McpServerConfig(
            id = "mcp-context7",
            slug = "context7",
            name = "Context7 Docs",
            summary = "Up-to-date framework & SDK documentation and code examples injected straight into context.",
            category = MarketplaceCategory.DOCS,
            transport = McpTransport.STREAMABLE_HTTP,
            url = "https://mcp.context7.com/mcp",
            requiresAuth = false,
            authHeaderName = "CONTEXT7_API_KEY",
            authHint = "Optional API key for higher rate limits",
            docsUrl = "https://context7.com"
        ),
        McpServerConfig(
            id = "mcp-deepwiki",
            slug = "deepwiki",
            name = "DeepWiki",
            summary = "Ask questions and inspect architecture wikis across public GitHub repositories.",
            category = MarketplaceCategory.DOCS,
            transport = McpTransport.STREAMABLE_HTTP,
            url = "https://mcp.deepwiki.com/mcp",
            requiresAuth = false,
            authHint = "No authentication required",
            docsUrl = "https://deepwiki.com"
        ),
        McpServerConfig(
            id = "mcp-huggingface",
            slug = "huggingface",
            name = "Hugging Face",
            summary = "Search models, datasets, Spaces, and ML research papers across the Hugging Face Hub.",
            category = MarketplaceCategory.DOCS,
            transport = McpTransport.STREAMABLE_HTTP,
            url = "https://huggingface.co/mcp",
            requiresAuth = false,
            authHeaderName = "Authorization",
            authHint = "Optional Bearer hf_... token for private repos",
            docsUrl = "https://huggingface.co/mcp"
        ),
        McpServerConfig(
            id = "mcp-github",
            slug = "github",
            name = "GitHub MCP",
            summary = "Inspect issues, pull requests, branches, code search, and repository metadata via GitHub.",
            category = MarketplaceCategory.CODE_GIT,
            transport = McpTransport.STREAMABLE_HTTP,
            url = "https://api.githubcopilot.com/mcp/",
            requiresAuth = true,
            authHeaderName = "Authorization",
            authHint = "Bearer <GitHub Personal Access Token>",
            docsUrl = "https://github.com/github/github-mcp-server"
        ),
        McpServerConfig(
            id = "mcp-linear",
            slug = "linear",
            name = "Linear",
            summary = "Read and update issues, project cycles, comments, and roadmaps directly from Linear.",
            category = MarketplaceCategory.WORKFLOW,
            transport = McpTransport.STREAMABLE_HTTP,
            url = "https://mcp.linear.app/mcp",
            requiresAuth = true,
            authHeaderName = "Authorization",
            authHint = "Bearer <Linear API key or OAuth token>",
            docsUrl = "https://linear.app/docs/mcp"
        ),
        McpServerConfig(
            id = "mcp-sentry",
            slug = "sentry",
            name = "Sentry",
            summary = "Investigate stack traces, recent crash issues, releases, and performance events in Sentry.",
            category = MarketplaceCategory.SECURITY,
            transport = McpTransport.STREAMABLE_HTTP,
            url = "https://mcp.sentry.dev/mcp",
            requiresAuth = true,
            authHeaderName = "Authorization",
            authHint = "Bearer <Sentry User Auth Token>",
            docsUrl = "https://docs.sentry.io/product/sentry-mcp/"
        ),
        McpServerConfig(
            id = "mcp-supabase",
            slug = "supabase",
            name = "Supabase",
            summary = "Inspect Postgres tables, run read/migration SQL, view logs, and manage Edge Functions.",
            category = MarketplaceCategory.WEB_DATA,
            transport = McpTransport.STREAMABLE_HTTP,
            url = "https://mcp.supabase.com/mcp",
            requiresAuth = true,
            authHeaderName = "Authorization",
            authHint = "Bearer <Supabase Personal Access Token>",
            docsUrl = "https://supabase.com/docs/guides/getting-started/mcp"
        ),
        McpServerConfig(
            id = "mcp-stripe",
            slug = "stripe",
            name = "Stripe",
            summary = "Query customers, subscriptions, invoices, payment intents, and official Stripe API docs.",
            category = MarketplaceCategory.WEB_DATA,
            transport = McpTransport.STREAMABLE_HTTP,
            url = "https://mcp.stripe.com",
            requiresAuth = true,
            authHeaderName = "Authorization",
            authHint = "Bearer <Stripe Restricted API Key>",
            docsUrl = "https://docs.stripe.com/mcp"
        )
    )

    val defaultSkills: List<SkillItemConfig> = listOf(
        SkillItemConfig(
            id = "skill-compose-architect",
            slug = "compose-architect",
            name = "Jetpack Compose Architect",
            summary = "Guides Material 3 state hoisting, adaptive layouts, 48dp touch targets, and smooth animations.",
            category = MarketplaceCategory.CODE_GIT,
            author = "Air Code",
            tags = listOf("Android", "Kotlin", "Compose", "M3"),
            markdownContent = """
                |---
                |name: compose-architect
                |description: Build crisp, accessible Jetpack Compose UIs with hoisted ViewModel state, 48dp minimum touch targets, reduced-motion awareness, and adaptive layouts.
                |---
                |
                |# Jetpack Compose Architect
                |
                |Follow these rules whenever designing or modifying Jetpack Compose screens and components:
                |
                |1. **State Hoisting & Performance**
                |   - Collect flows with `collectAsStateWithLifecycle()`.
                |   - Avoid reading fast-changing scroll or animation values directly inside high-level `@Composable` bodies; defer reads into `graphicsLayer {}`, `drawBehind {}`, or custom `Layout {}` measure/place blocks.
                |   - Derive filtered/grouped lists with `remember(...)` or `derivedStateOf`.
                |
                |2. **Accessibility & Ergonomics**
                |   - Keep interactive hit targets at least `48.dp x 48.dp`. Wrap smaller visuals in a `48.dp` container or apply `Modifier.minimumInteractiveComponentSize()` before visual sizing.
                |   - Supply non-null `contentDescription` on interactive icons and controls.
                |
                |3. **Edge-to-Edge & Adaptive Bounds**
                |   - Respect `statusBarsPadding()`, `navigationBarsPadding()`, and `imePadding()`.
                |   - Constrain primary columns with `widthIn(max = ...)` on tablets instead of stretching edge to edge.
                |
                |4. **Motion Discipline**
                |   - Check `rememberReducedMotion()` (or system animator scale) before running non-essential springs/transitions.
            """.trimMargin()
        ),
        SkillItemConfig(
            id = "skill-code-reviewer",
            slug = "code-reviewer",
            name = "Senior Diff & PR Reviewer",
            summary = "Audits git diffs for concurrency bugs, edge cases, resource leaks, and minimal change hygiene.",
            category = MarketplaceCategory.CODE_GIT,
            author = "Air Code",
            tags = listOf("Git", "Review", "Quality"),
            markdownContent = """
                |---
                |name: code-reviewer
                |description: Perform thorough engineering code reviews focusing on correctness, concurrency safety, error handling, edge cases, and minimal focused diffs.
                |---
                |
                |# Senior Diff & PR Reviewer
                |
                |When asked to review code or verify a completed change:
                |
                |1. **Inspect Actual Diffs First**: Read `git status` and `git diff` instead of relying on memory.
                |2. **Correctness & Edge Cases**: Check nullability, empty collections, off-by-one bounds, timezone/locale assumptions, and partial failure states.
                |3. **Concurrency & Lifecycle**: Verify shared mutable state uses locks/atomics, streams/coroutines cancel cleanly, and sockets/files close in `finally`.
                |4. **Actionable Findings**: Report concrete file paths, line numbers, impact, and exact fixes grouped by severity (`Critical`, `Warning`, `Suggestion`).
            """.trimMargin()
        ),
        SkillItemConfig(
            id = "skill-tdd-refactor",
            slug = "tdd-refactor",
            name = "Test-Driven Refactorer",
            summary = "Establishes failing unit tests before changing logic and keeps modules small, pure, and testable.",
            category = MarketplaceCategory.WORKFLOW,
            author = "Air Code",
            tags = listOf("Testing", "TDD", "Refactor"),
            markdownContent = """
                |---
                |name: tdd-refactor
                |description: Refactor code safely using test-driven cycles: write characterization tests first, isolate side effects behind interfaces, then simplify implementation.
                |---
                |
                |# Test-Driven Refactorer
                |
                |1. Identify pure decision logic vs side effects (network, filesystem, database, clock).
                |2. Write or run existing unit tests covering current behavior before editing production code.
                |3. Extract small, single-responsibility functions with explicit inputs and outputs.
                |4. Re-run the full relevant test suite after every refactor step and never leave skipped tests behind.
            """.trimMargin()
        ),
        SkillItemConfig(
            id = "skill-security-auditor",
            slug = "security-auditor",
            name = "Security & Secrets Auditor",
            summary = "Checks for hardcoded tokens, path traversal, unvalidated inputs, insecure TLS/IPC, and leaks.",
            category = MarketplaceCategory.SECURITY,
            author = "Air Code",
            tags = listOf("Security", "Secrets", "Audit"),
            markdownContent = """
                |---
                |name: security-auditor
                |description: Audit source code for credential leaks, path traversal, command injection, unsafe deserialization, and weak access checks.
                |---
                |
                |# Security & Secrets Auditor
                |
                |Inspect code changes for high-risk security issues:
                |
                |1. **Secrets Hygiene**: Ensure API keys, bearer tokens, and private credentials never appear in source files, logs, or error strings.
                |2. **Path & Command Safety**: Canonicalize user-supplied paths and verify containment inside workspace roots; avoid unescaped shell interpolation.
                |3. **Input Validation**: Validate external URLs, JSON payloads, and zip/tar entries against traversal (`..`) and size bombs.
                |4. **Auth & Transport**: Prefer HTTPS, encrypted key storage, and explicit auth tokens on local IPC sockets.
            """.trimMargin()
        ),
        SkillItemConfig(
            id = "skill-kotlin-coroutines",
            slug = "kotlin-coroutines",
            name = "Coroutines & Flow Specialist",
            summary = "Prevents cancellation swallowing, Main-thread IO, SharedFlow drops, and race conditions.",
            category = MarketplaceCategory.CODE_GIT,
            author = "Air Code",
            tags = listOf("Kotlin", "Coroutines", "Flow"),
            markdownContent = """
                |---
                |name: kotlin-coroutines
                |description: Design structured Kotlin Coroutines and StateFlow/SharedFlow pipelines without Main-thread blocking, leaked scopes, or swallowed CancellationExceptions.
                |---
                |
                |# Coroutines & Flow Specialist
                |
                |1. Never swallow `CancellationException` inside broad `catch (t: Throwable)` or `runCatching` blocks on suspend paths unless explicitly rethrown or handled safely.
                |2. Move blocking file/network/crypto calls to `Dispatchers.IO`.
                |3. Guard shared mutable state with `Mutex` or `StateFlow.update {}` rather than unsynchronized check-then-act.
                |4. Bind UI collection to `viewModelScope` and `collectAsStateWithLifecycle()`.
            """.trimMargin()
        ),
        SkillItemConfig(
            id = "skill-node-ts-debugger",
            slug = "node-ts-debugger",
            name = "Node & TypeScript Debugger",
            summary = "Diagnoses ESM/CJS module resolution, tsconfig errors, unhandled rejections, and memory leaks.",
            category = MarketplaceCategory.CODE_GIT,
            author = "Air Code",
            tags = listOf("Node.js", "TypeScript", "Debugging"),
            markdownContent = """
                |---
                |name: node-ts-debugger
                |description: Triage Node.js and TypeScript build or runtime failures including ESM vs CommonJS interop, strict type narrowing, and async stream errors.
                |---
                |
                |# Node & TypeScript Debugger
                |
                |1. Inspect `package.json` `"type"`, `exports`, and `tsconfig.json` `moduleResolution` before changing imports.
                |2. Add explicit error listeners on streams, child processes, and sockets to prevent uncaught `error` crashes.
                |3. Prefer narrow discriminated unions and `unknown` guards over `any` assertions.
                |4. Reproduce failures with minimal targeted scripts or test cases before patching.
            """.trimMargin()
        ),
        SkillItemConfig(
            id = "skill-sql-migration-pro",
            slug = "sql-migration-pro",
            name = "SQL & Room Migration Pro",
            summary = "Writes safe additive database migrations, indexes, and transactional Room/SQLite queries.",
            category = MarketplaceCategory.WEB_DATA,
            author = "Air Code",
            tags = listOf("SQL", "Room", "SQLite"),
            markdownContent = """
                |---
                |name: sql-migration-pro
                |description: Design backwards-compatible SQLite and Room database migrations, indices, and parameterized queries without data loss.
                |---
                |
                |# SQL & Room Migration Pro
                |
                |1. Always provide explicit `Migration(from, to)` objects rather than `fallbackToDestructiveMigration()` on user data.
                |2. Wrap multi-step table rebuilds or updates inside `@Transaction` / `BEGIN ... COMMIT`.
                |3. Index foreign keys and frequently filtered columns (`WHERE`, `ORDER BY`).
                |4. Never interpolate user input directly into SQL strings; always bind parameters.
            """.trimMargin()
        ),
        SkillItemConfig(
            id = "skill-api-contract-builder",
            slug = "api-contract-builder",
            name = "API & Schema Designer",
            summary = "Designs consistent REST/JSON-RPC endpoints, pagination, retries, and typed validation schemas.",
            category = MarketplaceCategory.WEB_DATA,
            author = "Air Code",
            tags = listOf("API", "JSON", "REST", "MCP"),
            markdownContent = """
                |---
                |name: api-contract-builder
                |description: Design predictable HTTP/JSON APIs and typed request/response schemas with clean error envelopes, timeouts, and pagination.
                |---
                |
                |# API & Schema Designer
                |
                |1. Define strict request and response types with explicit required vs optional fields.
                |2. Use consistent machine-readable error structures (`code`, `message`, `retryable`).
                |3. Enforce connect/read timeouts, bounded retries with backoff only on idempotent operations, and cursor pagination for lists.
            """.trimMargin()
        )
    )
}
