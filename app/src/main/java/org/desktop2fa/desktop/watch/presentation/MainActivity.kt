package org.desktop2fa.desktop.watch.presentation

import android.os.Bundle
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.view.MotionEvent
import android.view.KeyEvent
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import android.content.Context
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import org.desktop2fa.desktop.watch.presentation.theme.Desktop2faForWearOSTheme
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.activity.result.contract.ActivityResultContracts
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import androidx.compose.runtime.collectAsState
import org.desktop2fa.desktop.watch.transfer.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import org.desktop2fa.desktop.watch.presentation.theme.D2faColors
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.itemsIndexed
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import org.desktop2fa.desktop.watch.presentation.WatchButton as Button
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.delay
import org.desktop2fa.desktop.watch.vault.PasswordStrengthValidator
import org.desktop2fa.desktop.watch.vault.VaultSecurityManager
import java.io.File
import org.desktop2fa.desktop.watch.BuildConfig

open class MainActivity : ComponentActivity() {
    /** Debug test hosts can isolate storage; production always uses the application context. */
    protected open fun vaultContext(): Context = applicationContext
    /** Experimental UI exists only in the explicitly enabled receiver build. */
    protected open fun transferUiEnabled(): Boolean = BuildConfig.TRANSFER_RECEIVER_ENABLED

    internal var currentSession: VaultSession? = null
        private set
    internal var currentReceive: ManualReceiveSession? = null
        private set
    private var lanPermissionPending by mutableStateOf(false)
    private var lanPermissionNotice by mutableStateOf<String?>(null)
    private val lanPermissionRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // No endpoint, session, code or continuation is retained by this callback.
        lanPermissionPending = false
        lanPermissionNotice = if (granted) "Local network access granted. Tap Connect to start."
            else "Local network access denied. Allow it in app settings, then tap Connect again."
    }
    internal open fun hasTransferLanPermission(): Boolean = Build.VERSION.SDK_INT < 37 ||
        checkSelfPermission("android.permission.ACCESS_LOCAL_NETWORK") == PackageManager.PERMISSION_GRANTED
    internal open fun requestTransferLanPermission() {
        if (lanPermissionPending || Build.VERSION.SDK_INT < 37) return
        lanPermissionPending = true
        lanPermissionNotice = "Allow local network access to connect to the Desktop address."
        try { lanPermissionRequest.launch("android.permission.ACCESS_LOCAL_NETWORK") }
        catch (_: Exception) { lanPermissionPending = false; lanPermissionNotice = "Could not request local network access. No connection started." }
    }
    /** Test hosts can replace the whole attempt; ordinary builds never invoke network/native work. */
    internal open fun openReceiveAttempt(session: VaultSession, scope: kotlinx.coroutines.CoroutineScope,
        endpoint: TransferSocketEndpoint, pairing: TransferPairingScreen): ManualReceiveAttempt? {
        if (!BuildConfig.TRANSFER_RECEIVER_ENABLED || !hasTransferLanPermission()) return null
        val connectivity = getSystemService(ConnectivityManager::class.java) ?: return null
        val token = session.uiToken()
        return VaultReceiveController.open(session, scope, endpoint, null, { monotonicMillis() },
            { hasTransferLanPermission() && checkSessionDeadline() },
            { action -> hasTransferLanPermission() && networkAction(session, token, action) },
            ::createWatchTransferNativeApi, AndroidTransferWifiPort(connectivity), pairing,
            canDisplayCode = { codesActive })
    }

    internal open fun createSessionStorage(context: Context): VaultSessionStorage =
        VaultSessionStorage(File(context.filesDir, "vault.d2fa"), context.noBackupFilesDir) { VaultSecurityManager.clearPassword(context) }

    protected open fun monotonicMillis(): Long = SystemClock.elapsedRealtime()
    protected open fun wallClockMillis(): Long = System.currentTimeMillis()
    private val lockPolicy by lazy { SessionLockPolicy({ monotonicMillis() },
        if (transferUiEnabled()) 15 * 60_000L else 60_000L) }
    protected open fun deviceInteractive(): Boolean = getSystemService(PowerManager::class.java).isInteractive
    protected open fun deviceAuthenticationLocked(): Boolean = getSystemService(KeyguardManager::class.java).isDeviceLocked
    protected open fun deviceHasSecureLock(): Boolean = getSystemService(KeyguardManager::class.java).isDeviceSecure
    private var timeoutJob: Job? = null
    private var started = false
    private var resumed by mutableStateOf(false)
    private var focused by mutableStateOf(false)
    private var deviceReady by mutableStateOf(false)
    private var clockRevision by mutableStateOf(0)
    private var receiverRegistered = false
    private var unavailableLocked = false
    private var retainedScreenOffSession = false
    internal val codesActive: Boolean get() = resumed && focused && deviceReady
    internal fun notifyWallClockChanged() { checkSessionDeadline(); clockRevision++ }

    private val systemEvents = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                deviceReady = false
                handleUnavailableDevice()
            } else {
                checkSessionDeadline()
                clockRevision++
            }
        }
    }

    private fun invalidateSession() {
        retainedScreenOffSession = false
        lockPolicy.locked()
        timeoutJob?.cancel()
        // Before composition is bound there is no decrypted session to clear.
        // Do not race a deferred Lock's credential cleanup against initial startup.
        currentSession?.lock()
        currentReceive?.close()
    }

    private fun canRetainScreenOffSession(): Boolean = transferUiEnabled() && !deviceInteractive() &&
        deviceHasSecureLock() && !deviceAuthenticationLocked() && currentReceive?.isCurrent() != true &&
        currentSession?.canRetainForScreenOff == true && !lockPolicy.expired()

    private fun handleUnavailableDevice() {
        if (unavailableLocked) {
            // An authentication lock must still invalidate a previously retained dark-screen session.
            if (retainedScreenOffSession &&
                (deviceAuthenticationLocked() || !deviceHasSecureLock() || lockPolicy.expired())) invalidateSession()
            return
        }
        unavailableLocked = true
        if (canRetainScreenOffSession()) retainedScreenOffSession = currentSession?.pauseForScreenOff() == true
        else invalidateSession()
    }

    private fun activeTransfer(): Boolean = transferUiEnabled() && currentReceive?.hasActiveAttempt == true

    internal fun checkSessionDeadline(): Boolean {
        if (retainedScreenOffSession && (deviceAuthenticationLocked() || !deviceHasSecureLock())) invalidateSession()
        // A recreated window can already own focus without another Activity
        // callback. Reconcile before accepting input or publishing I/O results.
        focused = hasWindowFocus()
        deviceReady = deviceInteractive() &&
            // Wear OS may keep an insecure Keyguard showing but occluded by the
            // app. That is not an authentication-locked device (isDeviceLocked).
            !deviceAuthenticationLocked()
        if (!deviceReady) {
            // Cleanup may finish while the display stays off. Do not repeatedly
            // invalidate its new generation and schedule another cleanup.
            handleUnavailableDevice()
            return false
        }
        unavailableLocked = false
        if (lockPolicy.expired(suspendInactivity = activeTransfer())) { invalidateSession(); return false }
        return true
    }

    private fun scheduleDeadline() {
        timeoutJob?.cancel()
        if (activeTransfer()) return // Existing fixed protocol/session deadlines remain authoritative.
        val remaining = lockPolicy.remainingMillis() ?: return
        timeoutJob = lifecycleScope.launch {
            delay(remaining.coerceAtLeast(1))
            checkSessionDeadline()
            scheduleDeadline()
        }
    }

    private fun input(): Boolean {
        if (!checkSessionDeadline()) return false
        if (!started || !deviceReady) return false
        if (!lockPolicy.input(suspendInactivity = activeTransfer())) { invalidateSession(); return false }
        scheduleDeadline()
        return true
    }

    internal fun userAction(session: VaultSession, token: Any, action: () -> Unit) {
        if (currentSession === session && session.acceptsUiToken(token) && input() && session.acceptsUiToken(token)) action()
    }

    /** Incoming transport events check ownership/deadlines without renewing local inactivity. */
    internal fun networkAction(session: VaultSession, token: Any, action: () -> Unit): Boolean {
        if (!started || currentSession !== session || !session.acceptsUiToken(token) ||
            !checkSessionDeadline() || !session.acceptsUiToken(token)) return false
        action()
        return true
    }

    override fun onStart() {
        super.onStart()
        started = true
        lockPolicy.start()
        checkSessionDeadline()
        scheduleDeadline()
    }

    override fun onResume() {
        super.onResume()
        checkSessionDeadline()
        clockRevision++
        resumed = true
        scheduleDeadline()
    }

    override fun onPause() {
        currentReceive?.hideCode()
        resumed = false // Pause/focus loss alone is not departure, including extract IME.
        checkSessionDeadline() // Device lock/expired time still wins over an IME transition.
        super.onPause()
    }

    override fun onStop() {
        resumed = false
        started = false
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val retain = canRetainScreenOffSession()
        lockPolicy.stop(retainDeadline = retain)
        if (retain) retainedScreenOffSession = currentSession?.pauseForScreenOff() == true else invalidateSession()
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        checkSessionDeadline()
        // The callback is authoritative during the focus transition itself.
        focused = hasFocus
        if (!hasFocus) currentReceive?.hideCode()
        if (hasFocus) clockRevision++
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked in setOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE) && !input()) return true
        return super.dispatchTouchEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && !input()) return true
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_SCROLL && !input()) return true
        return super.dispatchGenericMotionEvent(event)
    }

    override fun onDestroy() {
        timeoutJob?.cancel()
        if (receiverRegistered) unregisterReceiver(systemEvents)
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        // Protect every screen, including transitions and unmasked key entry.
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(systemEvents, filter, Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(systemEvents, filter)
        receiverRegistered = true

        setContent {
            Desktop2faForWearOSTheme {
            val context = vaultContext()
            val coroutineScope = rememberCoroutineScope()

            val session = remember {
                VaultSession(coroutineScope, createSessionStorage(context), beforePublish = { checkSessionDeadline() },
                    onLocked = {
                        retainedScreenOffSession = false
                        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        lockPolicy.locked(); timeoutJob?.cancel()
                    })
            }
            val uiToken = session.uiToken()
            val act: (() -> Unit) -> Unit = { action -> userAction(session, uiToken, action) }
            val cleanup = if (transferUiEnabled()) ProcessTransferCleanup.owner else null
            val cleanupStatus = if (cleanup != null) cleanup.status.collectAsState().value else null
            val receive = remember(session) {
                cleanup?.let { ManualReceiveSession(session, coroutineScope, { monotonicMillis() },
                    { checkSessionDeadline() && codesActive }, { hasTransferLanPermission() }, it,
                    createAttempt = { endpoint, pairing -> openReceiveAttempt(session, coroutineScope, endpoint, pairing) }) }
            }
            LaunchedEffect(codesActive) { if (!codesActive) receive?.hideCode() }
            DisposableEffect(session) {
                currentSession = session
                currentReceive = receive
                onDispose {
                    try { receive?.dispose() }
                    finally {
                        if (currentReceive === receive) currentReceive = null
                        session.dispose()
                        if (currentSession === session) currentSession = null
                    }
                }
            }
            LaunchedEffect(session) { session.startup() }
            val scrollState = rememberScrollState()
            val reviewOwner = session.transferUiOwner
            val reviewCandidate = reviewOwner?.review
            val keepScreenAwake = resumed && deviceReady &&
                (session.isLoading || session.currentScreen == Screen.SPLASH ||
                    session.visibleOperation != null || receive?.keepsScreenAwake == true)
            LaunchedEffect(receive?.hasActiveAttempt) { scheduleDeadline() }
            DisposableEffect(keepScreenAwake) {
                val flag = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                if (keepScreenAwake) window.addFlags(flag) else window.clearFlags(flag)
                onDispose { window.clearFlags(flag) }
            }
            with(session) {
                if (isLoading || visibleOperation != null || currentScreen == Screen.SPLASH) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(D2faColors.Background)
                            .verticalScroll(rememberScrollState())
                            .padding(watchContentPadding()),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        BrandLogo()
                        Spacer(modifier = Modifier.height(8.dp))
                        WorkIndicator()
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = visibleOperation?.label ?: "Checking vault storage…", color = D2faColors.Accent)
                        Text("This can take a while on your watch.", color = D2faColors.Text)
                        if (visibleOperation?.writesStorage == true)
                            Text("Locking or stopping cannot undo a write already started. Review the result before retrying.",
                                color = D2faColors.Warning)
                        operationNotice?.let { Text(it, color = D2faColors.Warning) }
                        if (receive?.isCurrent() == true) {
                            val ticket = receive.ticket
                            Button(onClick = { act { if (receive.isCurrent(ticket)) receive.close() } }) {
                                Text("Stop transfer")
                            }
                        }
                        Button(onClick = { act { lock() } }, secondary = true) { Text("Lock Vault") }
                        TransferCleanupAction(cleanup, cleanupStatus, act)
                    }
                } else if (transferUiEnabled() && reviewOwner != null && reviewCandidate != null) {
                    key(reviewCandidate) {
                        TransferReviewScreen(
                            candidate = reviewCandidate,
                            onApprove = { act { reviewOwner.approve(reviewCandidate) } },
                            onCancel = { act { reviewOwner.cancelReview(reviewCandidate) } },
                            onLock = { act { reviewOwner.lockReview(reviewCandidate) } },
                        )
                    }
                } else if (transferUiEnabled() && transferMigrationReview != null) {
                    val migrationReview = requireNotNull(transferMigrationReview)
                    TransferActivationScreen(
                        onConfirm = { act { confirmTransferMigration(migrationReview) } },
                        onDecline = { act { cancelTransferMigration(migrationReview) } },
                        onLock = { act { lock() } },
                    )
                } else if (receive?.isCurrent() == true) {
                    val ticket = receive.ticket
                    val close = { if (receive.isCurrent(ticket)) receive.close() }
                    val lockReceive = { if (receive.isCurrent(ticket)) { session.lock(); receive.close() } }
                    if (receive.attempt == null) {
                        TransferManualAddressScreen(act,
                                onConnect = { endpoint ->
                                    // #111 security boundary: permission grants OS access, not receive consent.
                                    // Never retain this endpoint or auto-retry from the permission callback.
                                    if (receive.connect(ticket, endpoint) == ManualReceiveSession.Start.PERMISSION_REQUIRED)
                                        requestTransferLanPermission()
                                }, onCancel = close, onLock = lockReceive,
                                busy = lanPermissionPending || cleanupStatus != TransferCleanupOwner.Status.IDLE,
                                notices = {
                                    Text("Synthetic test accounts only. Experimental receiver.", color = D2faColors.Warning)
                                    (receive.notice ?: lanPermissionNotice)?.let { Text(it, color = D2faColors.Warning) }
                                    TransferCleanupAction(cleanup, cleanupStatus, act)
                                })
                    } else ManualReceiveProgress(receive, session, codesActive, cleanup, cleanupStatus, act, close, lockReceive)
                } else {
                    when (currentScreen) {
                        Screen.SPLASH -> {}

                        Screen.STORAGE_ERROR -> StorageErrorScreen(
                            listOfNotNull(errorMessage, cacheWarning, operationNotice).joinToString("\n").ifBlank { null },
                            onRetry = { act { startup() } }, onRecovery = { act { listRecovery() } }, busy = operationPending,
                            extraActions = { TransferCleanupAction(cleanup, cleanupStatus, act) },
                        )

                        Screen.RECOVERY -> RecoveryScreen(
                            candidates = recoveryCandidates,
                            password = passwordInput,
                            error = listOfNotNull(errorMessage, cacheWarning).joinToString("\n").ifBlank { null },
                            onPasswordChange = { value -> act { if (!operationPending) { passwordInput = value; errorMessage = null } } },
                            onOpen = { candidate -> act { openRecovery(candidate) } },
                            onBack = { act { leaveRecovery() } },
                            busy = operationPending,
                        )

                        Screen.SETUP -> {
                            val focusManager = LocalFocusManager.current
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(D2faColors.Background)
                                    .imePadding()
                                    .verticalScroll(scrollState)
                                    .padding(watchContentPadding()),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                BrandLogo()
                                WatchHeading("Create Vault")
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = passwordInput,
                                    enabled = !operationPending,
                                    onValueChange = { value -> act {
                                        if (!operationPending) {
                                            passwordInput = value
                                            val res = PasswordStrengthValidator.evaluate(value)
                                            errorMessage = if (!res.isValid) res.feedback else null
                                        }
                                    } },
                                    label = { Text("Master Password") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        autoCorrectEnabled = false,
                                        imeAction = ImeAction.Next
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onNext = { focusManager.moveFocus(FocusDirection.Next) }
                                    ),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = D2faColors.Text,
                                        unfocusedTextColor = D2faColors.Text,
                                        focusedBorderColor = D2faColors.Accent,
                                        unfocusedBorderColor = D2faColors.Muted
                                    )
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = passwordConfirmationInput,
                                    enabled = !operationPending,
                                    onValueChange = { value -> act {
                                        if (!operationPending) {
                                            passwordConfirmationInput = value
                                            errorMessage = null
                                        }
                                    } },
                                    label = { Text("Confirm Password") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        autoCorrectEnabled = false,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = { act { setup() } }
                                    ),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = D2faColors.Text,
                                        unfocusedTextColor = D2faColors.Text,
                                        focusedBorderColor = D2faColors.Accent,
                                        unfocusedBorderColor = D2faColors.Muted
                                    )
                                )
                                if (errorMessage != null) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(text = errorMessage!!, color = D2faColors.Error)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                cacheWarning?.let { Text(it, color = D2faColors.Warning) }
                                operationNotice?.let { Text(it, color = D2faColors.Warning) }
                                Text("Your vault stays on this watch.", color = D2faColors.Muted)
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { act { setup() } },
                                    enabled = !operationPending
                                ) {
                                    Text("Initialize Vault")
                                }
                            }
                        }

                        Screen.UNLOCK -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(D2faColors.Background)
                                    .imePadding()
                                    .verticalScroll(scrollState)
                                    .padding(watchContentPadding()),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                BrandLogo(compact = true)
                                WatchHeading("Unlock Vault")
                                if (operationPending) {
                                    WorkIndicator()
                                    Text(if (clearingCache) "Removing remembered password…" else "Finishing previous operation…", color = D2faColors.Text)
                                }
                                operationNotice?.let { Text(it, color = D2faColors.Warning) }
                                cacheWarning?.let { Text(it, color = D2faColors.Warning) }
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = passwordInput,
                                    enabled = !operationPending,
                                    onValueChange = { value -> act { if (!operationPending) passwordInput = value } },
                                    label = { Text("Password") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        autoCorrectEnabled = false,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = { act { unlock() } }
                                    ),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = D2faColors.Text,
                                        unfocusedTextColor = D2faColors.Text,
                                        focusedBorderColor = D2faColors.Accent,
                                        unfocusedBorderColor = D2faColors.Muted
                                    )
                                )
                                if (errorMessage != null) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(text = errorMessage!!, color = D2faColors.Error)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { act { unlock() } },
                                    enabled = !operationPending
                                ) {
                                    Text("Unlock")
                                }
                                TransferCleanupAction(cleanup, cleanupStatus, act)
                                if (errorMessage != null) {
                                    Button(onClick = { act { listRecovery() } }, enabled = !operationPending) {
                                        Text("Review recovery files")
                                    }
                                }
                            }
                        }

                        Screen.MAIN -> {
                            var tick by remember { mutableStateOf(0L) }
                            val currentTime = remember(tick, codesActive, clockRevision) {
                                if (codesActive) wallClockMillis() / 1000 else 0L
                            }
                            LaunchedEffect(codesActive, clockRevision) {
                                if (codesActive) while (true) {
                                    delay(1000L - Math.floorMod(wallClockMillis(), 1000L))
                                    tick++
                                }
                            }

                            val listState = rememberTransformingLazyColumnState(
                                initialAnchorItemIndex = addedAccountIndex?.plus(1) ?: 0
                            )
                            val entries = activeVault?.entries ?: emptyList()
                            // Composition-local only: Lock/disposal discards this navigation state.
                            var detailIndex by remember { mutableStateOf<Int?>(null) }
                            val detail = detailIndex?.let(entries::getOrNull)
                            if (detail != null) {
                                AccountDetailScreen(detail, currentTime, codesActive,
                                    onBack = { act { detailIndex = null } }, onLock = { act { lock() } })
                            } else {

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(D2faColors.Background)
                                    .padding(horizontal = 0.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                TransformingLazyColumn(
                                    state = listState,
                                    contentPadding = watchContentPadding(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                ) {
                                    item {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            BrandLogo()
                                            WatchHeading("Accounts")
                                            Text("${entries.size} on this watch", color = D2faColors.Muted)
                                            recoverySource?.let { source ->
                                                Text("Recovery view: $source. Read only; no files changed.", color = D2faColors.Warning)
                                            }
                                            Spacer(modifier = Modifier.height(8.dp))
                                        }
                                    }

                                    if (entries.isEmpty()) {
                                        item {
                                            Text(text = "No accounts", color = D2faColors.Muted)
                                        }
                                    } else {
                                        // Legacy vaults may contain duplicate names and secrets. The
                                        // current list only appends entries, so positions stay stable.
                                        itemsIndexed(entries, key = { index, _ -> "entry-$index" }) { index, entry ->

                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 5.dp)
                                                    .background(D2faColors.Surface, shape = RoundedCornerShape(17.dp))
                                                    .clickable(role = Role.Button, onClickLabel = "View account") { act { detailIndex = index } }
                                                    .padding(12.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                if (index == addedAccountIndex && successMessage != null) {
                                                    Text("Account added", color = D2faColors.Success)
                                                }
                                                Text(text = entry.issuer ?: "Service", color = D2faColors.Text,
                                                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                                Text(text = entry.accountName ?: "", color = D2faColors.Muted)
                                                Spacer(modifier = Modifier.height(4.dp))
                                                if (codesActive) AccountCode(accountCodeState(entry, currentTime), entry.period)
                                                else Text("Codes paused", color = D2faColors.Muted)
                                            }
                                        }
                                    }

                                    item {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            AddAccountAction(recoveryReadOnly = recoverySource != null, onAdd = { act { addAccount() } })
                                            if (transferUiEnabled() && recoverySource == null && activeVault?.data?.version == 1) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Button(onClick = { act { requestTransferMigration() } }, enabled = !operationPending) {
                                                    Text("Prepare transfer storage")
                                                }
                                            }
                                            if (receive != null && recoverySource == null && activeVault?.data?.version == 2) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Button(onClick = { act { lanPermissionNotice = null; receive.open() } },
                                                    enabled = !operationPending && cleanupStatus == TransferCleanupOwner.Status.IDLE && transferUiOwner == null) {
                                                    Text("Receive from Desktop")
                                                }
                                            }
                                            TransferCleanupAction(cleanup, cleanupStatus, act)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Button(onClick = { act { lock() } }, secondary = true) { Text("Lock Vault") }
                                            if (successMessage != null) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(text = successMessage!!, color = D2faColors.Success)
                                            }
                                            if (errorMessage != null) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(text = errorMessage!!, color = D2faColors.Error)
                                            }
                                            cacheWarning?.let { Text(it, color = D2faColors.Warning) }
                                            Spacer(modifier = Modifier.height(16.dp))
                                        }
                                    }
                                }
                            }
                            }
                        }

                        Screen.ADD_ACCOUNT -> {
                            AccountWizard(
                                state = wizardState,
                                onEdit = { value -> act { if (!operationPending) wizardState = wizardState.edit(value) } },
                                onSubmit = { act { submitAccount() } },
                                onBack = { act { if (!operationPending) wizardState = wizardState.back() } },
                                onCancel = { act { cancelDraft() } },
                                onLock = { act { lock() } },
                                notice = operationNotice,
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

enum class Screen {
    SPLASH, SETUP, UNLOCK, MAIN, ADD_ACCOUNT, STORAGE_ERROR, RECOVERY
}
