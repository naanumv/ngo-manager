package mv.mns.ngo

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.lifecycle.repeatOnLifecycle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import mv.mns.ngo.auth.Auth
import mv.mns.ngo.auth.AuthResult
import mv.mns.ngo.auth.SignedInPerson
import mv.mns.ngo.data.AccessSource
import mv.mns.ngo.data.HistorySource
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.MyOrganisationsSource
import mv.mns.ngo.data.PlatformSource
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.account.ConfirmEmailScreen
import mv.mns.ngo.ui.home.SignedInArea
import mv.mns.ngo.ui.theme.NgoTheme
import mv.mns.ngo.ui.Display
import mv.mns.ngo.ui.welcome.SignInSection
import mv.mns.ngo.ui.welcome.WelcomeScreen

// AppCompatActivity (not plain ComponentActivity) so in-app language switching works on Android 7 to 12.
class MainActivity : AppCompatActivity() {

    private val auth = Auth()
    private val organisations = MyOrganisationsSource()
    private val platform = PlatformSource()
    private val access = AccessSource()
    private val people = PeopleSource()
    private val history = HistorySource()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Display.load(this)
        mv.mns.ngo.data.Push.init(this)
        mv.mns.ngo.ui.home.HomeLayout.load(this)
        // The fonts documents (PDFs) are written in, kept in the app.
        mv.mns.ngo.ui.documents.DocumentFonts.init(this)
        openTappedOrganisation(intent)
        if (intent?.getBooleanExtra(AppUpdates.EXTRA_OPEN_UPDATES, false) == true) AppUpdates.openRequested.value = true
        mv.mns.ngo.ui.finance.SharedReceipt.take(this, intent) || mv.mns.ngo.ui.home.SharedContent.take(this, intent)
        setContent { NgoTheme { App() } }
    }

    /** A tapped notification opens its organisation (when the app is already open, too). */
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        // The update notification tapped while the app is open: App updates opens.
        if (intent.getBooleanExtra(AppUpdates.EXTRA_OPEN_UPDATES, false)) { AppUpdates.openRequested.value = true; return }
        // A receipt shared while the app is open: Home opens Finance for it.
        if (mv.mns.ngo.ui.finance.SharedReceipt.take(this, intent)) return
        // Text, a document or a link shared while the app is open: Home asks where it goes.
        if (mv.mns.ngo.ui.home.SharedContent.take(this, intent)) return
        if (intent.hasExtra(Notifications.EXTRA_ORG)) {
            openTappedOrganisation(intent)
            // Started afresh (not recreated, which would keep the screen the person was on).
            startActivity(android.content.Intent(this, MainActivity::class.java)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK))
        }
    }

    private fun openTappedOrganisation(intent: android.content.Intent?) {
        val org = intent?.getStringExtra(Notifications.EXTRA_ORG)?.takeIf { it.isNotBlank() } ?: return
        mv.mns.ngo.ui.home.openOnStart(this, org)
        intent.getStringExtra(Notifications.EXTRA_CLASS)?.takeIf { it.isNotBlank() }?.let { Notifications.openClass.value = org to it }
        intent.getStringExtra(Notifications.EXTRA_NOTICE)?.takeIf { it.isNotBlank() }?.let { Notifications.openNotice.value = org to it }
        intent.getStringExtra(Notifications.EXTRA_TASK)?.takeIf { it.isNotBlank() }?.let { Notifications.openTask.value = org to it }
    }

    /** Chooses the screen from the sign-in state, and runs each sign-in action with its status. */
    @Composable
    private fun App() {
        var person by remember { mutableStateOf(auth.current()) }
        var busy by remember { mutableStateOf(false) }
        var notice by remember { mutableStateOf<Notice?>(null) }
        val scope = rememberCoroutineScope()
        // Signed in from "Register a new organisation": the request form, not "not registered".
        var registering by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }

        DisposableEffect(Unit) {
            val stop = auth.watch { person = it }
            onDispose { stop() }
        }
        // Each time the app comes to the screen: a newer published version is looked for (AppUpdates).
        val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
        androidx.compose.runtime.LaunchedEffect(owner) {
            owner.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
                AppUpdates.onAppOpen(appContext)
                // The account as it is now (owner, 2026-12-28: a password chosen from the emailed link still showed "Set
                // a password"): signing in again is not needed, but the app only learns of it when the account is read
                // again, as the sign-in listener says nothing about a new way to sign in.
                if (person != null && auth.refreshQuietly()) person = auth.current()
            }
        }

        fun perform(onDone: Notice? = null, action: suspend () -> AuthResult) {
            busy = true
            notice = null
            scope.launch {
                notice = when (val result = action()) {
                    AuthResult.Done -> onDone
                    AuthResult.Cancelled -> null
                    is AuthResult.Problem -> Notice(result.message, args = result.args)
                }
                busy = false
            }
        }

        val current: SignedInPerson? = person
        // This phone's address for notifications, kept for whoever is signed in with a confirmed email.
        androidx.compose.runtime.LaunchedEffect(current?.email, current?.emailConfirmed) {
            if (current?.emailConfirmed == true) mv.mns.ngo.data.Push.register()
        }
        when {
            current == null -> WelcomeScreen(versionName = BuildConfig.VERSION_NAME) {
                SignInSection(
                    busy = busy,
                    notice = notice,
                    onGoogle = { perform { auth.signInWithGoogle(this@MainActivity, getString(R.string.default_web_client_id)) } },
                    onSignIn = { email, password -> perform { auth.signInWithEmail(email, password) } },
                    onPasswordLink = { email ->
                        val sentTo = mv.mns.ngo.auth.SignInInput.cleanEmail(email)
                        perform(onDone = Notice(R.string.password_link_sent, isError = false, args = listOf(sentTo))) {
                            auth.sendPasswordLink(this@MainActivity, email)
                        }
                    }
                )
                mv.mns.ngo.ui.welcome.RegisterOrganisationSection(busy) {
                    registering = true
                    perform {
                        auth.signInWithGoogle(this@MainActivity, getString(R.string.default_web_client_id), forRequest = true)
                            .also { if (it != AuthResult.Done) registering = false }
                    }
                }
            }
            !current.emailConfirmed -> ConfirmEmailScreen(
                person = current,
                busy = busy,
                notice = notice,
                onConfirmed = {
                    perform {
                        val result = auth.refresh()
                        person = auth.current()
                        if (result == AuthResult.Done && person?.emailConfirmed != true) {
                            AuthResult.Problem(R.string.confirm_not_yet)
                        } else result
                    }
                },
                onResend = { perform(onDone = Notice(R.string.confirm_resent, isError = false)) { auth.resendConfirmation() } },
                onSignOut = { scope.launch { auth.signOut(this@MainActivity); notice = null } }
            )
            else -> SignedInArea(
                person = current,
                source = organisations,
                platform = platform,
                access = access,
                people = people,
                history = history,
                onSignOut = { scope.launch { auth.signOut(this@MainActivity); registering = false; notice = null } },
                registering = registering,
                onPasswordLink = { auth.sendPasswordLink(this@MainActivity, current.email) },
                onNotRegistered = { email ->
                    scope.launch { auth.signOut(this@MainActivity, clearPhone = false); notice = Notice(R.string.signed_out_not_registered, args = listOf(email)) }
                }
            )
        }
    }
}
