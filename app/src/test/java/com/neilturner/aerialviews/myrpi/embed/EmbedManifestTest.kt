package com.neilturner.aerialviews.myrpi.embed

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.w3c.dom.Element
import java.io.File
import java.util.Properties
import javax.xml.parsers.DocumentBuilderFactory

/** Reads the merged manifest of this variant (AGP names it in the unit-test config). */
class EmbedManifestTest {
    private val manifest: Element by lazy {
        val config =
            javaClass.classLoader.getResourceAsStream("com/android/tools/test_config.properties")
        assertNotNull(config, "test_config.properties missing: isIncludeAndroidResources must be on")
        val path = Properties().apply { config.use { load(it) } }.getProperty("android_merged_manifest")
        assertNotNull(path, "no merged manifest in test config")
        DocumentBuilderFactory
            .newInstance()
            .apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(File(path))
            .documentElement
    }

    private fun Element.android(name: String): String = getAttributeNS(ANDROID, name)

    private fun elements(tag: String) =
        manifest.getElementsByTagName(tag).let { list ->
            (0 until list.length).map {
                list.item(it) as Element
            }
        }

    @Test
    fun `the embed permission is signature level`() {
        val permission = elements("permission").single { it.android("name") == EmbedProtocol.PERMISSION }
        assertEquals("signature", permission.android("protectionLevel"))
    }

    @Test
    fun `the embed service is exported behind that permission and answers the embed action`() {
        val service = elements("service").single { it.android("name").endsWith(".myrpi.embed.EmbedService") }
        assertEquals("true", service.android("exported"))
        assertEquals(EmbedProtocol.PERMISSION, service.android("permission"))
        val actions = service.getElementsByTagName("action")
        val names = (0 until actions.length).map { (actions.item(it) as Element).android("name") }
        assertEquals(listOf(EmbedProtocol.ACTION), names)
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
    }
}
