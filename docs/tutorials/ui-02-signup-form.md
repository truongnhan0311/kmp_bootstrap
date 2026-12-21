# UI 2 · A sign-up form with validation

**You will build:** a 4-field form with per-field rules, errors shown at the right moment, a busy submit button and server errors.

**Uses:** `rememberFormState`, `FormState.field`/`submit`/`values`/`errors`/`isValid`, `FieldState`, `AppField`, `AppCheckbox`, `AppAlert`, `AppButton(busy)`, `H2`.

## Full code

The code below is copied verbatim from an example file that is compiled and rendered by a test, so it always works with the current kit.

<!-- snippet: tut-ui-signup-form -->
```kotlin
/** Server call: null = success, a string = an error to show the user. */
typealias Submit = suspend (name: String, email: String, password: String) -> String?

@Composable
fun SignupForm(submit: Submit, onDone: () -> Unit) {
    val form = rememberFormState()
    val name = form.field("name", required = true)
    val email = form.field("email", required = true) { if ("@" !in it) "Invalid email" else null }
    val password = form.field("password", required = true) { if (it.length < 8) "At least 8 characters" else null }
    val confirm = form.field("confirm") { if (it != password.value) "Passwords do not match" else null }
    var agree by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var serverError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Stack(gap = 4) {
        H2("Create account")
        serverError?.let { AppAlert(it, destructive = true) }          // server error, separate from field errors
        AppField("Name", name)                                         // errors show after typing, or after the first submit
        AppField("Email", email, keyboard = KeyboardType.Email)
        AppField("Password", password, password = true, hint = "At least 8 characters")
        AppField("Repeat password", confirm, password = true)
        AppCheckbox(agree, { agree = it }, "I agree to the terms")
        AppButton("Sign up", fullWidth = true, busy = busy, enabled = agree, onClick = {
            form.submit { v ->                                         // runs only when every field is valid; otherwise shows all errors
                busy = true; serverError = null
                scope.launch {
                    serverError = submit(v.getValue("name"), v.getValue("email"), v.getValue("password"))
                    busy = false
                    if (serverError == null) onDone()
                }
            }
        })
    }
}
```
<!-- /snippet -->

## Step by step

1. `form.field(name, required, rule)` creates a field; `rule` returns an error string or `null`. A rule may read another field (the repeat field reads `password.value`).
2. A field shows its error only after the user typed in it (`touched`) or pressed submit once (`submitted`): no errors on a fresh form.
3. `form.submit { values -> }` runs the block only when every field is valid; otherwise it reveals all errors and returns `false`.
4. The server call runs in `rememberCoroutineScope()`; `busy = true` dims the button and blocks a second tap.
5. Server errors (email taken…) go in an `AppAlert(destructive = true)` above the form, apart from field errors.
6. Built-in words ("Required", show/hide password) follow the kit's `Language.current` (en/vi).

## Common mistakes

- Creating `FormState()` without `remember` → typed text is lost on every recomposition. Use `rememberFormState()`.
- Reusing a field name: calling `field("email")` twice returns the **same** field.
- Client validation does not replace server validation: always show what the server returns.

## Check it

- Test: `./gradlew -PdesktopOnly=true -I tools/google-maven.init.gradle.kts :appkit-ui:desktopTest --tests '*TutorialScreenshotTest*' (signupForm)`.
- Images (light + dark): `appkit-ui/build/screenshots/tut-signup-{light,dark}.png`.

[← All tutorials](README.md)
