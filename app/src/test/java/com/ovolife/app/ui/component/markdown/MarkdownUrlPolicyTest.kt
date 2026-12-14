package com.ovolife.app.ui.component.markdown

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownUrlPolicyTest {
    @Test
    fun allowsOnlyHttpsGitHubResources() {
        assertTrue(MarkdownUrlPolicy.isAllowedResourceUrl("https://github.com/user-attachments/assets/abc"))
        assertTrue(MarkdownUrlPolicy.isAllowedResourceUrl("https://raw.githubusercontent.com/org/repo/main/a.png"))
        assertFalse(MarkdownUrlPolicy.isAllowedResourceUrl("http://github.com/a.png"))
        assertFalse(MarkdownUrlPolicy.isAllowedResourceUrl("https://evil.example/a.png"))
        assertFalse(MarkdownUrlPolicy.isAllowedResourceUrl("file:///etc/passwd"))
    }

    @Test
    fun externalLinksAllowOnlyWebSchemes() {
        assertTrue(MarkdownUrlPolicy.isSafeExternalUrl("https://github.com"))
        assertTrue(MarkdownUrlPolicy.isSafeExternalUrl("http://example.com"))
        assertFalse(MarkdownUrlPolicy.isSafeExternalUrl("javascript:alert(1)"))
        assertFalse(MarkdownUrlPolicy.isSafeExternalUrl("intent://evil"))
    }
}
