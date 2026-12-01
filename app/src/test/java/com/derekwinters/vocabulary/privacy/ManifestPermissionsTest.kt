package com.derekwinters.vocabulary.privacy

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.w3c.dom.Element

/**
 * Requirement IDs refer to docs/spec/privacy.md. The privacy policy (docs/privacy.md) and its
 * Play data safety answers describe exactly this permission set; a change here must change them
 * in the same pull request.
 */
class ManifestPermissionsTest {

    private val androidNs = "http://schemas.android.com/apk/res/android"
    private val toolsNs = "http://schemas.android.com/tools"
    private val dynamicReceiverPermission =
        "\${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"

    private fun isRemoval(element: Element) = element.getAttributeNS(toolsNs, "node") == "remove"

    private fun elements(tag: String): List<Element> {
        val nodes = parseManifest().getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    /**
     * Unit tests normally run with the module directory (app/) as the working directory; the
     * repository root is tried too. Reads the source manifest, not the merged one.
     */
    private fun manifest(): File {
        val candidates = listOf("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml")
            .map { File(it) }
        val found = candidates.firstOrNull { it.isFile }
        assertNotNull(
            "manifest not found; tried ${candidates.joinToString { it.absolutePath }}",
            found,
        )
        return found!!
    }

    private fun parseManifest() =
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(manifest())

    /** Permissions the manifest asks for; `tools:node="remove"` entries take one away instead. */
    private fun declaredPermissions(): Set<String> =
        listOf("uses-permission", "uses-permission-sdk-23").flatMap { elements(it) }
            .filterNot(::isRemoval)
            .map { it.getAttributeNS(androidNs, "name") }
            .toSet()

    // PRIV-001: the app declares no INTERNET permission, so nothing can leave the device.
    @Test
    fun internetPermissionIsNotDeclared() {
        assertFalse(
            "INTERNET must not be declared (PRIV-001); update docs/privacy.md first",
            "android.permission.INTERNET" in declaredPermissions(),
        )
    }

    // PRIV-003: the declared permission set is exactly notifications and boot completed. Adding
    // or removing any permission fails here until the spec and policy change.
    @Test
    fun permissionSetIsExactlyTheDocumentedTwo() {
        assertEquals(
            setOf(
                "android.permission.POST_NOTIFICATIONS",
                "android.permission.RECEIVE_BOOT_COMPLETED",
            ),
            declaredPermissions(),
        )
    }

    // PRIV-003: androidx.core merges in its DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION, both as a
    // <permission> and a <uses-permission>; the manifest removes both so the APK keeps exactly the
    // two above, and declares no permission of its own. CI checks the built APK with aapt2.
    @Test
    fun mergedDynamicReceiverPermissionIsRemoved() {
        val removed = { tag: String ->
            elements(tag).filter(::isRemoval).map { it.getAttributeNS(androidNs, "name") }.toSet()
        }
        assertEquals(setOf(dynamicReceiverPermission), removed("permission"))
        assertEquals(setOf(dynamicReceiverPermission), removed("uses-permission"))
        assertEquals(
            "the app declares no <permission> of its own (PRIV-003)",
            emptyList<Element>(),
            elements("permission").filterNot(::isRemoval),
        )
    }

    // notifications.md NOTIF-003 invariant: the app never declares exact alarms.
    @Test
    fun exactAlarmPermissionsAreNotDeclared() {
        val declared = declaredPermissions()
        for (exact in listOf("android.permission.SCHEDULE_EXACT_ALARM", "android.permission.USE_EXACT_ALARM")) {
            assertFalse("$exact must not be declared (NOTIF-003)", exact in declared)
        }
    }

    private fun receivers(): Map<String, Element> {
        val nodes = parseManifest().getElementsByTagName("receiver")
        return (0 until nodes.length).map { nodes.item(it) as Element }
            .associateBy { it.getAttributeNS(androidNs, "name") }
    }

    private fun actionsOf(receiver: Element): Set<String> {
        val nodes = receiver.getElementsByTagName("action")
        return (0 until nodes.length).map { (nodes.item(it) as Element).getAttributeNS(androidNs, "name") }.toSet()
    }

    // notifications.md NOTIF-004: the alarm receiver is reachable only by the app's own alarm.
    @Test
    fun alarmReceiverIsNotExported() {
        val receiver = receivers()[".notifications.ReminderAlarmReceiver"]
        assertNotNull("ReminderAlarmReceiver must be declared (NOTIF-004)", receiver)
        assertEquals("false", receiver!!.getAttributeNS(androidNs, "exported"))
        assertEquals(emptySet<String>(), actionsOf(receiver))
    }

    // notifications.md NOTIF-008: the alarm is re-armed after boot, time and zone changes and an update.
    @Test
    fun rescheduleReceiverHearsTheNotif008Broadcasts() {
        val receiver = receivers()[".notifications.ReminderRescheduleReceiver"]
        assertNotNull("ReminderRescheduleReceiver must be declared (NOTIF-008)", receiver)
        assertEquals("false", receiver!!.getAttributeNS(androidNs, "exported"))
        assertEquals(
            setOf(
                "android.intent.action.BOOT_COMPLETED",
                "android.intent.action.TIME_SET",
                "android.intent.action.TIMEZONE_CHANGED",
                "android.intent.action.MY_PACKAGE_REPLACED",
            ),
            actionsOf(receiver),
        )
    }

    // PRIV-004, BACKUP-010: the policy says Android's device backup covers all of the app's data.
    // That holds only while allowBackup is "true" with no backup rules; changing either changes
    // the policy.
    @Test
    fun backupIsAllowedWithNoBackupRules() {
        val application = parseManifest().getElementsByTagName("application").item(0) as Element
        assertEquals(
            "allowBackup must stay \"true\" (PRIV-004); update docs/privacy.md first",
            "true",
            application.getAttributeNS(androidNs, "allowBackup"),
        )
        assertFalse(
            "fullBackupContent must not be set (PRIV-004); update docs/privacy.md first",
            application.hasAttributeNS(androidNs, "fullBackupContent"),
        )
        assertFalse(
            "dataExtractionRules must not be set (PRIV-004); update docs/privacy.md first",
            application.hasAttributeNS(androidNs, "dataExtractionRules"),
        )
    }
}
