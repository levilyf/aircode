package com.example.workspace

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspacePathSafetyTest {
    @Test
    fun acceptsWorkspaceRootAndNestedPaths() {
        val root = File("/tmp/aircode-workspaces")
        assertTrue(isPathWithinDirectory(root, root))
        assertTrue(isPathWithinDirectory(root, File(root, "project/src/main.kt")))
    }

    @Test
    fun rejectsSiblingDirectoryWithSharedPrefix() {
        val root = File("/tmp/aircode-workspaces")
        val sibling = File("/tmp/aircode-workspaces-evil/project")
        assertFalse(isPathWithinDirectory(root, sibling))
    }

    @Test
    fun rejectsParentTraversal() {
        val root = File("/tmp/aircode-workspaces")
        val escaped = File(root, "../outside")
        assertFalse(isPathWithinDirectory(root, escaped))
    }
}
