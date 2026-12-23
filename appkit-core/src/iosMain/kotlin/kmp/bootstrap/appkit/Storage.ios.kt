package kmp.bootstrap.appkit

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFAllocatorDefault
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDefaults
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding

private class DefaultsStore(private val prefix: String) : KeyValueStore {
    private val d = NSUserDefaults.standardUserDefaults
    override fun get(key: String): String? = d.stringForKey(prefix + key)
    override fun put(key: String, value: String?) { if (value == null) d.removeObjectForKey(prefix + key) else d.setObject(value, prefix + key) }
}

actual fun platformPrefs(name: String): KeyValueStore = DefaultsStore("$name.")

/** Keychain (genericPassword), readable only after the first unlock and never moved to another device. */
actual fun platformSecrets(name: String): KeyValueStore = KeychainStore(service = name)

/**
 * Keychain with PLAIN CoreFoundation APIs (CF dictionaries + `CFDictionaryAddValue`), not `NSMutableDictionary.setObject`: the `kSec*` constants are `CFStringRef`s,
 * casting them to `NSCopyingProtocol` does not compile on Kotlin/Native ("Argument type mismatch: Any? / NSCopyingProtocol" on Codemagic) and
 * `CFBridgingRelease` on shared constants releases them by mistake. Our own strings/data get `CFBridgingRetain` (+1) and `CFRelease` once the dictionary holds its copy.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private class KeychainStore(private val service: String) : KeyValueStore {
    private fun addOwned(dict: CFMutableDictionaryRef?, key: COpaquePointer?, value: Any?) {
        val cf = CFBridgingRetain(value)
        CFDictionaryAddValue(dict, key, cf)
        CFRelease(cf)
    }

    /** The shared query: genericPassword class + service + account (= key). The caller must `CFRelease` it. */
    private fun newQuery(key: String): CFMutableDictionaryRef? {
        val dict = CFDictionaryCreateMutable(kCFAllocatorDefault, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        CFDictionaryAddValue(dict, kSecClass, kSecClassGenericPassword)
        addOwned(dict, kSecAttrService, service)
        addOwned(dict, kSecAttrAccount, key)
        return dict
    }

    override fun get(key: String): String? = memScoped {
        val query = newQuery(key)
        CFDictionaryAddValue(query, kSecReturnData, kCFBooleanTrue)
        CFDictionaryAddValue(query, kSecMatchLimit, kSecMatchLimitOne)
        val out = alloc<CFTypeRefVar>()
        val status = SecItemCopyMatching(query, out.ptr)
        CFRelease(query)
        if (status != errSecSuccess) return@memScoped null
        val data = CFBridgingRelease(out.value) as? NSData ?: return@memScoped null // SecItemCopyMatching returns +1: take ownership
        NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
    }

    override fun put(key: String, value: String?) {
        val old = newQuery(key)
        SecItemDelete(old)
        CFRelease(old)
        if (value == null) return
        val data = (value as NSString).dataUsingEncoding(NSUTF8StringEncoding) ?: return
        val query = newQuery(key)
        addOwned(query, kSecValueData, data)
        // Readable only after the first unlock and never moved to another device (not in iCloud backups).
        CFDictionaryAddValue(query, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
        SecItemAdd(query, null)
        CFRelease(query)
    }
}
