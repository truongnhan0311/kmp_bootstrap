# HIG 3 · An inbox with swipe actions

**You will build:** a Mail-style list: swipe right to mark read, swipe left to delete or flag, swipe all the way to delete at once.

**Uses:** `HigSwipeRow`, `HigSwipeAction`, `higSection(style = HigSectionStyle.Plain)`, `HigSectionScope`, `HigRow`, `mutableStateListOf`.

## Full code

The code below is copied verbatim from an example file that is compiled and rendered by a test, so it always works with the current kit.

<!-- snippet: tut-hig-inbox -->
```kotlin
data class Mail(val id: Int, val from: String, val subject: String, val flagged: Boolean = false, val read: Boolean = false)

@Composable
fun Inbox(initial: List<Mail>) {
    val mails = remember { mutableStateListOf(*initial.toTypedArray()) }
    HigScaffold(topBar = { HigNavigationBar("Inbox") }) { padding ->
        LazyColumn(contentPadding = padding) {
            higSection(key = "mails", style = HigSectionStyle.Plain) {
                mails.forEach { m ->
                    item(separatorInset = 16.dp) {
                        HigSwipeRow(
                            // swipe right: mark read · swipe left: delete (full swipe deletes at once, like Mail) and flag
                            startActions = listOf(HigSwipeAction(if (m.read) "Unread" else "Read", SystemColors.blue.light, AppIcons.Check) {
                                mails[mails.indexOf(m)] = m.copy(read = !m.read)
                            }),
                            endActions = listOf(
                                HigSwipeAction("Delete", SystemColors.red.light, AppIcons.Trash) { mails.remove(m) },
                                HigSwipeAction(if (m.flagged) "Unflag" else "Flag", SystemColors.orange.light, AppIcons.Bell) {
                                    mails[mails.indexOf(m)] = m.copy(flagged = !m.flagged)
                                },
                            ),
                            background = H.colors.background,          // Plain section: page background, not the card background
                        ) {
                            HigRow(m.from, subtitle = m.subject + if (m.flagged) "  ⚑" else "",
                                icon = if (m.read) null else AppIcons.Bell, onClick = {})
                        }
                    }
                }
            }
        }
    }
}
```
<!-- /snippet -->

## Step by step

1. `startActions` appear on a right swipe, `endActions` on a left swipe; each button is `actionWidth` (74dp) wide.
2. Releasing past 60% of the row width (`fullSwipe = true`) runs the **first** action of that side, like swipe-to-delete in Mail.
3. While a row is open, tapping its content only closes the row and does not click the content (like iOS).
4. The swipe row `background` must match the section: `HigSectionStyle.Plain` → `H.colors.background`; InsetGrouped (default) → `secondaryGroupedBackground`.
5. Screen readers get the actions as custom accessibility actions of the row, no swiping needed.

## Common mistakes

- Keeping the list in a plain `List` → nothing redraws after delete. Use `mutableStateListOf` or your ViewModel state.
- A delete without any undo → add an "Undo" toast or a trash folder.

## Check it

- Test: `./gradlew -PdesktopOnly=true -I tools/google-maven.init.gradle.kts :appkit-hig:desktopTest --tests '*HigTutorialTest*' (inbox) and HigBehaviorTest.openSwipeRowClosesOnTapWithoutClickingContent`.
- Images (light + dark): `appkit-hig/build/screenshots/tut-hig-inbox-{light,dark}.png`.

[← All tutorials](README.md)
