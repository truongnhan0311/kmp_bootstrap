# HIG 4 · Asking the user: action sheet, alert, bottom sheet

**You will build:** an Options button opening an action sheet; "Delete photo" confirming with an alert; a Filters button opening a bottom sheet with controls.

**Uses:** `HigActionSheet`, `HigAlertDialog`, `HigBottomSheet`, `HigDialogAction`, `HigActionRole`, `HigButton`, `HigButtonStyle`, `HigButtonSize`.

## Full code

The code below is copied verbatim from an example file that is compiled and rendered by a test, so it always works with the current kit.

<!-- snippet: tut-hig-dialogs -->
```kotlin
@Composable
fun PhotoActions(onShare: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var filters by remember { mutableStateOf(false) }
    var filter by remember { mutableIntStateOf(0) }
    var strength by remember { mutableFloatStateOf(0.7f) }

    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HigButton("Options", onClick = { menu = true }, style = HigButtonStyle.Tinted)
        HigButton("Filters", onClick = { filters = true }, style = HigButtonStyle.Gray)
    }
    // 1) Action sheet: several choices; Cancel is moved to its own button at the bottom.
    HigActionSheet(menu, { menu = false }, title = "This photo", actions = listOf(
        HigDialogAction("Share", onClick = onShare),
        HigDialogAction("Delete photo", HigActionRole.Destructive) { confirm = true },   // opens the confirm alert
        HigDialogAction("Cancel", HigActionRole.Cancel) {},
    ))
    // 2) Alert: confirm before something that cannot be undone. Two buttons → side by side, Cancel on the left.
    HigAlertDialog(confirm, { confirm = false }, "Delete photo?", "It will be deleted from all your devices.", actions = listOf(
        HigDialogAction("Cancel", HigActionRole.Cancel) {},
        HigDialogAction("Delete", HigActionRole.Destructive, onDelete),
    ))
    // 3) Bottom sheet: any content; drag down past 1/4 of its height or fling to close.
    HigBottomSheet(filters, { filters = false }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HigText("Filters", style = H.type.headline)
            HigSegmentedControl(listOf("Original", "Warm", "Cool", "Mono"), filter, { filter = it })
            HigText("Strength ${(strength * 100).toInt()}%", style = H.type.footnote, color = H.colors.secondaryLabel)
            HigSlider(strength, { strength = it })
            HigButton("Done", onClick = { filters = false }, size = HigButtonSize.Large, fullWidth = true)
        }
    }
}
```
<!-- /snippet -->

## Step by step

1. Each choice is `HigDialogAction(label, role, onClick)`; `role`: `Default`, `Preferred` (accent filled), `Destructive` (red), `Cancel`.
2. Tapping a button runs `onClick` and then calls `onDismissRequest` for you.
3. The action sheet moves the `Cancel` action into its own button at the bottom; tapping outside closes it.
4. Alert: 2 buttons → side by side (Cancel on the left); 3 or more → stacked (Cancel last). Tapping outside does **not** close an alert.
5. Bottom sheet: drag down past 1/4 of its height or fling to close; it slides out from where you dragged it. If the app ignores `onDismissRequest`, it springs back.
6. To open an alert from an action sheet button, just set a flag (`confirm = true`); the sheet closes first.

## Common mistakes

- Keeping `visible` inside a child that gets recreated → the dialog reopens by itself. Keep the flag in the screen.
- Using an alert for a list of many choices → use an action sheet.

## Check it

- Test: `./gradlew -PdesktopOnly=true -I tools/google-maven.init.gradle.kts :appkit-hig:desktopTest --tests '*HigTutorialTest*' (actionSheet, bottomSheet) and HigBehaviorTest.bottomSheetDraggedClosedDoesNotJumpBack`.
- Images (light + dark): `appkit-hig/build/screenshots/tut-hig-action-sheet-*.png`, `tut-hig-bottom-sheet-*.png`.

[← All tutorials](README.md)
