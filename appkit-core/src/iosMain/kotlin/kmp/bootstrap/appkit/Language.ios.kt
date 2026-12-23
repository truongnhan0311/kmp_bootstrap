package kmp.bootstrap.appkit

import platform.Foundation.NSLocale
import platform.Foundation.preferredLanguages

/** `preferredLanguages` lists the user's languages by preference, e.g. "vi-VN" — take the language part of the first. */
actual fun systemLanguage(): String = (NSLocale.preferredLanguages.firstOrNull() as? String) ?: "en"
