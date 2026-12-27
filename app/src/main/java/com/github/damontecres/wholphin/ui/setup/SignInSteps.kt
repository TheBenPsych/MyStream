package com.github.damontecres.wholphin.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.QuietLook
import com.github.damontecres.wholphin.ui.touch.Dialog
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.util.LoadingState

/*
 * Signing in (Ben 2026-12-27). A TV shows a square for your phone's camera: point, tap Yes, done. Or type it with the
 * same letters as Search, one question to a page: name, then password. A phone has both boxes on one page. When it
 * doesn't work the page itself says why, and what you typed stays.
 */

private enum class SignInStep { PHONE, NAME, PASSWORD }

/** What the sign-in pages need from the Who's watching page */
class SignInActions(
    val login: (name: String, password: String) -> Unit,
    val startPhone: () -> Unit,
    val stopPhone: () -> Unit,
    val clearError: () -> Unit,
    val openDebug: () -> Unit,
    val close: () -> Unit,
    /** Somebody new may be on the wrong server; null when the page is for one person */
    val changeServer: (() -> Unit)?,
)

/** Signing in with a phone's camera, or with a code */
class PhoneSignIn(
    val allowed: Boolean,
    val code: String?,
    val problem: SignInProblem?,
    /** What the square holds for [code]: Glowfin's own page with a Yes on it, or Jellyfin's page to type the code in */
    val square: (code: String) -> String,
    /** The square opens Glowfin's page, where Yes is enough */
    val yesIsEnough: Boolean,
)

@Composable
fun SignInScreens(
    serverName: String,
    knownName: String?,
    phone: PhoneSignIn,
    /** Signing in failed: what went wrong (null when nothing did) */
    error: LoadingState.Error?,
    attempts: Int,
    actions: SignInActions,
) {
    val isTv = rememberIsTv()
    val typeFirst = if (knownName.isNullOrBlank()) SignInStep.NAME else SignInStep.PASSWORD
    var name by rememberSaveable { mutableStateOf(knownName.orEmpty()) }
    var password by remember { mutableStateOf("") }
    // (a phone starts with its two boxes; the code is its second page)
    var step by rememberSaveable { mutableStateOf(if (isTv && phone.allowed) SignInStep.PHONE else typeFirst) }
    val problem = remember(error) { error?.let { signInProblemFor(it.exception, name) } }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(attempts, error) { busy = false }
    val signIn: () -> Unit = {
        if (name.isBlank()) {
            step = SignInStep.NAME
        } else if (!busy) {
            actions.clearError()
            busy = true
            actions.login(name.trim(), password)
        }
    }
    // Typing a password stops the code (Jellyfin only lets one sign-in happen at a time), so it starts again here
    LaunchedEffect(step, attempts) {
        if (step == SignInStep.PHONE && phone.code == null) actions.startPhone()
    }
    val goTo: (SignInStep) -> Unit = {
        actions.clearError()
        step = it
    }
    val goBack: () -> Unit = {
        when {
            isTv && step == SignInStep.PASSWORD && knownName.isNullOrBlank() -> {
                goTo(SignInStep.NAME)
            }

            isTv && step != SignInStep.PHONE && phone.allowed -> {
                goTo(SignInStep.PHONE)
            }

            !isTv && step == SignInStep.PHONE -> {
                actions.stopPhone()
                goTo(typeFirst)
            }

            else -> {
                actions.clearError()
                actions.stopPhone()
                actions.close()
            }
        }
    }
    Dialog(
        onDismissRequest = goBack,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        QuietPage(QuietLook.Plum) {
            when {
                isTv && step == SignInStep.PHONE -> {
                    TvPhonePage(phone, onType = { goTo(typeFirst) }, onTryAgain = actions.startPhone, onChangeServer = actions.changeServer)
                }

                isTv -> {
                    // (each question is its own page, so its letters start fresh)
                    key(step) {
                        TvTypePage(
                            naming = step == SignInStep.NAME,
                            serverName = serverName,
                            name = name,
                            password = password,
                            onName = { name = it },
                            onPassword = {
                                password = it
                                if (problem != null) actions.clearError()
                            },
                            problem = problem,
                            busy = busy,
                            attempts = attempts,
                            phoneAllowed = phone.allowed,
                            onNext = { goTo(SignInStep.PASSWORD) },
                            onSignIn = signIn,
                            onPhone = { goTo(SignInStep.PHONE) },
                            actions = actions,
                        )
                    }
                }

                step == SignInStep.PHONE -> {
                    CodeOnAPhone(phone, onTryAgain = actions.startPhone, onType = goBack)
                }

                else -> {
                    PhoneForm(
                        serverName = serverName,
                        name = name,
                        password = password,
                        onName = {
                            name = it
                            if (problem != null) actions.clearError()
                        },
                        onPassword = {
                            password = it
                            if (problem != null) actions.clearError()
                        },
                        toPassword = step == SignInStep.PASSWORD,
                        onNext = { step = SignInStep.PASSWORD },
                        problem = problem,
                        busy = busy,
                        attempts = attempts,
                        phoneAllowed = phone.allowed,
                        onSignIn = signIn,
                        onCode = { goTo(SignInStep.PHONE) },
                        actions = actions,
                    )
                }
            }
        }
    }
}

/** A TV: the square for a phone's camera */
@Composable
private fun TvPhonePage(
    phone: PhoneSignIn,
    onType: () -> Unit,
    onTryAgain: () -> Unit,
    onChangeServer: (() -> Unit)?,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocusWhenReady() }
    val code = phone.code
    val noCode = code == null && phone.problem != null
    Row(horizontalArrangement = Arrangement.spacedBy(52.dp), modifier = Modifier.padding(start = QUIET_SIDE, top = 112.dp)) {
        if (code != null) QuietQr(remember(code, phone.yesIsEnough) { phone.square(code) }, 290.dp)
        Column(Modifier.widthIn(max = 540.dp)) {
            QuietHeadline(if (noCode) "Type it here for now" else "Sign in with\nyour phone")
            QuietLine(
                text =
                    when {
                        noCode -> phone.problem?.line.orEmpty()
                        code == null -> "One moment."
                        phone.yesIsEnough -> "Point its camera at the square, then tap Yes.\nThat's all. This TV lets you in."
                        else -> "Point its camera at the square, sign in there, and type this code: ${spaced(code)}"
                    },
                modifier = Modifier.padding(top = 14.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 26.dp)) {
                QuietButton("Type it here", Modifier.focusRequester(first), onClick = onType)
                if (noCode) QuietButton("Try again", onClick = onTryAgain)
                if (onChangeServer != null) QuietButton("Change server", onClick = onChangeServer)
            }
            if (code != null && phone.yesIsEnough) CameraWontDoIt(code)
        }
    }
}

@Composable
private fun CameraWontDoIt(code: String) {
    Text(
        text =
            buildAnnotatedString {
                append("Camera won't do it? In Glowfin on your phone, open Sign in a TV and type ")
                withStyle(SpanStyle(color = QuietLook.Words, fontWeight = FontWeight.Medium, fontSize = QuietLook.name)) {
                    append(spaced(code))
                }
            },
        color = QuietLook.Quiet,
        fontSize = BenflixType.body,
        lineHeight = BenflixType.body * 1.55f,
        modifier = Modifier.padding(top = 30.dp).widthIn(max = 430.dp),
    )
}

/** "482 916": a code in two halves is easier to type over */
internal fun spaced(code: String): String = if (code.length == 6) code.take(3) + " " + code.drop(3) else code

@Composable
private fun TvTypePage(
    naming: Boolean,
    serverName: String,
    name: String,
    password: String,
    onName: (String) -> Unit,
    onPassword: (String) -> Unit,
    problem: SignInProblem?,
    busy: Boolean,
    attempts: Int,
    phoneAllowed: Boolean,
    onNext: () -> Unit,
    onSignIn: () -> Unit,
    onPhone: () -> Unit,
    actions: SignInActions,
) {
    if (naming) {
        TypePage(
            kind = TypeKind.NAME,
            question = "What's your name?",
            line = "The one Ben set up for you on $serverName.",
            value = name,
            onValue = onName,
            hidden = false,
            buttons = {
                QuietButton("Next", enabled = name.isNotBlank(), onClick = onNext)
                if (!phoneAllowed) actions.changeServer?.let { QuietButton("Change server", onClick = it) }
            },
        )
        return
    }
    var show by remember { mutableStateOf(false) }
    TypePage(
        kind = TypeKind.PASSWORD,
        question = problem?.title ?: "Hi ${called(name)}. Your password?",
        line = problem?.line ?: "No password? Press Sign in.",
        value = password,
        onValue = onPassword,
        hidden = !show,
        buttons = {
            QuietButton(
                label =
                    when {
                        busy -> "Signing in"
                        problem != null -> "Try again"
                        else -> "Sign in"
                    },
                onClick = onSignIn,
            )
            QuietButton(if (show) "Hide it" else "Show it") { show = !show }
            if (problem != null && phoneAllowed) QuietButton("Use my phone", onClick = onPhone)
        },
        under = {
            if (attempts > 2) {
                QuietButton("Trouble signing in? Show details for Ben", Modifier.padding(top = 12.dp), onClick = actions.openDebug)
            }
        },
    )
}

/** "maya" typed on a TV is Maya */
internal fun called(name: String): String = name.trim().replaceFirstChar { it.titlecase() }

/** A phone or tablet: both boxes on one page */
@Composable
private fun BoxScope.PhoneForm(
    serverName: String,
    name: String,
    password: String,
    onName: (String) -> Unit,
    onPassword: (String) -> Unit,
    toPassword: Boolean,
    onNext: () -> Unit,
    problem: SignInProblem?,
    busy: Boolean,
    attempts: Int,
    phoneAllowed: Boolean,
    onSignIn: () -> Unit,
    onCode: () -> Unit,
    actions: SignInActions,
) {
    Column(
        modifier =
            Modifier
                .align(Alignment.TopCenter)
                // The buttons stay above the keyboard instead of hiding behind it
                .imePadding()
                .quietPhoneColumn(),
    ) {
        QuietHeadline(problem?.title ?: "Sign in")
        QuietLine(problem?.line ?: "To $serverName", Modifier.padding(top = 8.dp, bottom = 22.dp))
        QuietField(
            label = "Name",
            value = name,
            onValue = onName,
            kind = TypeKind.NAME,
            focusFirst = !toPassword,
            onDone = onNext,
            tag = "sign_in_name",
        )
        QuietField(
            label = "Password, if you have one",
            value = password,
            onValue = onPassword,
            kind = TypeKind.PASSWORD,
            focusFirst = toPassword,
            onDone = onSignIn,
            tag = "sign_in_password",
            modifier = Modifier.padding(top = 20.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 26.dp)) {
            QuietButton(if (busy) "Signing in" else "Sign in", main = true, enabled = name.isNotBlank(), onClick = onSignIn)
            if (phoneAllowed) QuietButton("Use a code instead", onClick = onCode)
            actions.changeServer?.let { QuietButton("Change server", onClick = it) }
            if (attempts > 2) QuietButton("Show details for Ben", onClick = actions.openDebug)
        }
    }
}

/** A phone that signs in with a code from another phone or TV that is already in */
@Composable
private fun BoxScope.CodeOnAPhone(
    phone: PhoneSignIn,
    onTryAgain: () -> Unit,
    onType: () -> Unit,
) {
    val code = phone.code
    val noCode = code == null && phone.problem != null
    Column(
        modifier =
            Modifier
                .align(Alignment.TopCenter)
                .quietPhoneColumn(),
    ) {
        QuietHeadline(if (noCode) "No code right now" else "Sign in with a code")
        QuietLine(
            text =
                if (noCode) {
                    phone.problem?.line.orEmpty()
                } else {
                    "On a phone or TV that's already in, open your picture, then Sign in a phone or TV, and type this there."
                },
            modifier = Modifier.padding(top = 8.dp),
        )
        if (!noCode) {
            Text(
                text = code?.let(::spaced) ?: "One moment",
                color = QuietLook.Words,
                fontSize = QuietLook.typed,
                fontWeight = FontWeight.Light,
                modifier = Modifier.padding(top = 26.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 34.dp)) {
            if (noCode) QuietButton("Try again", main = true, onClick = onTryAgain)
            QuietButton("Type it in instead", onClick = onType)
        }
    }
}
