# UI 3 · A settings screen

**You will build:** a grouped settings screen with a switch, a dropdown, a segmented choice, and a confirmation before deleting.

**Uses:** `SettingsGroup` (`row`, `switch`, `item`), `Select`, `Option`, `Segmented`, `ConfirmDialog`, `AppIcons`.

## Full code

The code below is copied verbatim from an example file that is compiled and rendered by a test, so it always works with the current kit.

<!-- snippet: tut-ui-settings -->
```kotlin
@Composable
fun SettingsScreen(onSignOut: () -> Unit, onDeleteAccount: () -> Unit) {
    var enabled by remember { mutableStateOf(true) }
    var sound by remember { mutableStateOf<String?>("chime") }
    var theme by remember { mutableStateOf("system") }
    var askDelete by remember { mutableStateOf(false) }

    Page {
        ScreenHeader("Settings")
        SettingsGroup("Notifications", footer = "Quiet hours: no sound, notifications still show.") {
            switch("Allow notifications", enabled, { enabled = it }, icon = AppIcons.Bell)
            item {                                                     // custom rows still get separators
                Box(Modifier.p(4)) {
                    Select(listOf(Option("chime", "Chime"), Option("beep", "Beep"), Option("none", "Silent")), sound, { sound = it },
                        enabled = enabled)
                }
            }
        }
        SettingsGroup("Appearance") {
            item {
                Box(Modifier.p(4)) {
                    Segmented(listOf("light" to "Light", "dark" to "Dark", "system" to "System"), theme, { theme = it })
                }
            }
        }
        SettingsGroup("Account") {
            row("Sign out", icon = AppIcons.User, onClick = onSignOut)
            row("Delete account", icon = AppIcons.Trash, destructive = true, chevron = false, onClick = { askDelete = true })
        }
    }
    ConfirmDialog(askDelete, "Delete account?", "All your data will be removed and cannot be recovered.",
        confirmLabel = "Delete", destructive = true,
        onConfirm = { askDelete = false; onDeleteAccount() }, onDismiss = { askDelete = false })
}
```
<!-- /snippet -->

## Step by step

1. `SettingsGroup(title, footer) { … }` draws the card and the separators between rows.
2. `row(...)` with `onClick` gets a › chevron automatically; drop it with `chevron = false` (delete rows).
3. `switch(...)`: tapping the whole row toggles too, and it has an accessibility label.
4. `item { }` for custom rows (`Select`, `Segmented`…) that still get separators.
5. `ConfirmDialog(open, …, destructive = true)` for actions that cannot be undone. The screen owns the open flag (`askDelete`).

## Common mistakes

- Calling `onDeleteAccount()` straight from the row without asking → one mistaken tap loses data.
- `Select` is awkward for long lists (more than ~10 items): use `Combobox` (it has a search box).

## Check it

- Test: `./gradlew -PdesktopOnly=true -I tools/google-maven.init.gradle.kts :appkit-ui:desktopTest --tests '*TutorialScreenshotTest*' (settings)`.
- Images (light + dark): `appkit-ui/build/screenshots/tut-settings-{light,dark}.png`.

[← All tutorials](README.md)
