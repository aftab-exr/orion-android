package com.aaftab.orion

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.WindowInsets
import android.widget.TextView
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import com.aaftab.orion.databinding.MainBinding
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class MainActivity : OrionActivity() {
    private val scope = MainScope()
    private val session = Session(AndroidDevice(this), scope)
    private lateinit var ui: MainBinding
    private val expire = Runnable { clearSession() }

    private var voicePhase = Phase.IDLE
    private var requested = false
    private var permissionPending = false
    private var resumed = false
    private val language get() = appearance.language
    private val voice = Voice(this, ::voiceStatus, { ui.root.level(it) }) { command ->
        voiceStatus(Phase.IDLE, 0)
        session.submit(command, language)
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        ui = MainBinding.inflate(layoutInflater)
        setContentView(ui.root)
        ui.language.setSelection(language.ordinal)
        ui.spoken.isChecked = appearance.spoken
        ui.reduce.isChecked = appearance.reduced
        ui.preferences.setOnClickListener {
            if (ui.panel.visibility == View.VISIBLE) applySettings() else showPanel(true)
        }
        ui.applySettings.setOnClickListener { applySettings() }
        ui.quickAccess.isChecked = appearance.quickAccess
        ui.quickAccess.setOnClickListener {
            if (!ui.quickAccess.isChecked) {
                appearance.quickAccess = false
                QuickAccess.hide(this)
                ui.quickHelp.setText(R.string.quick_help)
            } else if (android.os.Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ui.quickAccess.isChecked = false
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 63)
            } else enableQuickAccess()
        }
        ui.checkVoice.setOnClickListener {
            startActivity(android.content.Intent(this, ProbeActivity::class.java))
        }
        ui.manage.setOnClickListener {
            val intent = android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.fromParts("package", packageName, null))
            runCatching { startActivity(intent) }.onFailure { ui.access.setText(R.string.unavailable) }
        }
        ui.resetOptions.setOnClickListener {
            android.app.AlertDialog.Builder(this).setMessage(R.string.reset_prompt)
                .setNegativeButton(R.string.cancel_call, null)
                .setPositiveButton(R.string.reset_options) { _, _ ->
                    WakePanel.endMonitoring(this)
                    getSharedPreferences("wake", MODE_PRIVATE).edit().remove("phrase").apply()
                    appearance.reset()
                    QuickAccess.hide(this)
                    ui.direct.isChecked = false
                    recreate()
                }.show()
        }
        ui.assistant.setOnClickListener { startActivity(android.content.Intent(this, AssistantActivity::class.java)) }
        ui.mic.setOnClickListener {
            if (voicePhase != Phase.IDLE && voicePhase != Phase.ERROR) clearSession()
            else startVoice()
        }
        val available = checkSelfPermission(Manifest.permission.INTERNET) == PackageManager.PERMISSION_GRANTED
        ui.online.setText(if (available) R.string.online_info else R.string.search_info)
        ui.direct.visibility = if (available) View.VISIBLE else View.GONE
        ui.direct.setOnCheckedChangeListener { _, checked ->
            session.enableDirect(available && checked)
            val state = session.state.value
            if (state is WebStep.Review) render(state)
        }
        ui.reduce.setOnCheckedChangeListener { _, checked ->
            appearance.reduced = checked
            drawPhase()
        }
        ui.spoken.setOnCheckedChangeListener { _, enabled ->
            appearance.spoken = enabled
            if (!enabled && session.state.value is State.Answer) stopVoice()
        }
        ui.input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                stopVoice()
                session.clear()
                scheduleExpiry()
            }
        })
        ui.runCommand.setOnClickListener { submit() }
        ui.clear.setOnClickListener { clearSession() }
        ui.input.setOnEditorActionListener { _, action, event ->
            when {
                action == EditorInfo.IME_ACTION_GO -> { submit(); true }
                event?.keyCode == KeyEvent.KEYCODE_ENTER -> {
                    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) submit()
                    true
                }
                else -> false
            }
        }
        showPanel(!appearance.welcomed)
        scope.launch { session.state.collect { render(it) } }
    }

    private fun showPanel(open: Boolean) {
        clearSession()
        window.insetsController?.hide(WindowInsets.Type.ime())
        ui.panel.visibility = if (open) View.VISIBLE else View.GONE
        ui.commands.visibility = if (open) View.GONE else View.VISIBLE
        ui.preferences.setText(if (open) R.string.done else R.string.preferences)
        ui.heading.setText(if (appearance.welcomed) R.string.preferences else R.string.welcome)
        ui.intro.visibility = if (appearance.welcomed) View.GONE else View.VISIBLE
        ui.applySettings.setText(if (appearance.welcomed) R.string.done else R.string.begin)
        if (open) refreshAccess()
        ui.scroll.scrollTo(0, 0)
    }

    private fun applySettings() {
        val selected = Language.entries[ui.language.selectedItemPosition.coerceAtLeast(0)]
        val changed = selected != language
        appearance.select(selected)
        if (changed) recreate() else showPanel(false)
    }

    private fun refreshAccess() {
        fun access(permission: String) = getString(
            if (checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED)
                R.string.granted else R.string.not_granted
        )
        val service = runCatching {
            android.speech.SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
        }.getOrDefault(false)
        ui.access.text = getString(R.string.access_summary, access(Manifest.permission.RECORD_AUDIO),
            access(Manifest.permission.READ_CONTACTS), access(Manifest.permission.CALL_PHONE),
            getString(if (service) R.string.available else R.string.missing))
    }

    private fun enableQuickAccess() {
        val enabled = QuickAccess.show(this)
        appearance.quickAccess = enabled
        ui.quickAccess.isChecked = enabled
        ui.quickHelp.setText(if (enabled) R.string.quick_help else R.string.quick_blocked)
    }

    private fun startVoice() {
        WakePanel.endMonitoring(this)
        clearSession()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            listenCommand()
        } else if (requested && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            voiceStatus(Phase.ERROR, R.string.voice_denied)
        } else {
            requested = true
            permissionPending = true
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 10)
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code == 63) {
            if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) enableQuickAccess()
            else ui.quickHelp.setText(R.string.quick_blocked)
            return
        }
        if (code == 11 || code == 12) {
            val message = when {
                results.firstOrNull() == PackageManager.PERMISSION_GRANTED -> R.string.access_granted
                code == 11 -> R.string.contacts_denied
                else -> R.string.calls_denied
            }
            ui.voiceStatus.setText(message)
            return
        }
        if (code != 10 || !permissionPending) return
        permissionPending = false
        if (results.firstOrNull() != PackageManager.PERMISSION_GRANTED) {
            voiceStatus(Phase.ERROR, R.string.voice_denied)
        } else if (resumed) {
            listenCommand()
        } else {
            // A dialog can pause the Activity. Require a fresh tap after returning.
            voiceStatus(Phase.IDLE, 0)
        }
    }

    private var localJob: kotlinx.coroutines.Job? = null

    private fun listenCommand() {
        if (language != Language.ENGLISH || !WakePanel.localEnglish) return voice.listen(language)
        voiceStatus(Phase.CHECKING, R.string.checking)
        localJob = scope.launch {
            val result = kotlinx.coroutines.withTimeoutOrNull(12_000) {
                WakePanel.once(applicationContext) { voiceStatus(Phase.LISTENING, R.string.listening) }
            }
            localJob = null
            if (!resumed || !hasWindowFocus()) return@launch voiceStatus(Phase.IDLE, 0)
            when {
                result == null -> voiceStatus(Phase.ERROR, R.string.voice_timeout)
                result.isEmpty() -> voice.listen(language)
                else -> {
                    voiceStatus(Phase.IDLE, 0)
                    session.submit(result, language)
                }
            }
        }
    }

    private fun stopVoice() {
        localJob?.cancel()
        localJob = null
        voice.stop()
        voiceStatus(Phase.IDLE, 0)
    }

    private fun voiceStatus(phase: Phase, message: Int) {
        voicePhase = phase
        val busy = phase != Phase.IDLE && phase != Phase.ERROR
        ui.voiceStatus.setText(if (message == 0) R.string.voice_info else message)
        ui.mic.setText(if (busy) R.string.stop else R.string.mic)
        ui.language.isEnabled = !busy
        drawPhase()
        scheduleExpiry()
    }

    private fun drawPhase() {
        val phase = if (voicePhase != Phase.IDLE) voicePhase else when (session.state.value) {
            State.Thinking, State.LookingUp -> Phase.THINKING
            WebStep.Fetching -> Phase.THINKING
            is WebStep -> Phase.CHOICE
            is CallStep -> Phase.CHOICE
            is State.Choose -> Phase.CHOICE
            is State.Handoff -> Phase.HANDOFF
            is State.Error -> Phase.ERROR
            else -> Phase.IDLE
        }
        ui.root.show(phase, ui.reduce.isChecked)
    }

    private fun submit() {
        val text = ui.input.text.toString()
        ui.input.text.clear()
        if (text.isNotBlank()) session.submit(text, language)
    }

    private fun scheduleExpiry() {
        ui.root.removeCallbacks(expire)
        if (voicePhase != Phase.IDLE || session.state.value != State.Idle || ui.input.text.isNotEmpty()) {
            ui.root.postDelayed(expire, 20_000)
        }
    }

    private fun clearSession() {
        stopVoice()
        ui.input.text.clear()
        session.clear()
        ui.root.removeCallbacks(expire)
    }

    private fun render(state: State) {
        drawPhase()
        ui.options.removeAllViews()
        ui.example.visibility = if (state == State.Idle) View.VISIBLE else View.GONE
        ui.result.text = when (state) {
            State.Idle -> getString(R.string.ready)
            State.Thinking -> getString(R.string.thinking)
            State.LookingUp -> getString(R.string.looking_up)
            is WebStep -> renderWeb(state)
            is CallStep -> renderCall(state)
            is State.Answer -> state.text
            is State.Choose -> {
                state.apps.forEach { app ->
                    option(getString(R.string.choice, app.label, app.packageName)) { session.select(state, app) }
                }
                getString(R.string.choose)
            }
            is State.Handoff -> {
                option(getString(R.string.settings)) { session.select(state) }
                val name = getString(when (state.request.radio) {
                    Radio.WIFI -> R.string.wifi
                    Radio.BLUETOOTH -> R.string.bluetooth
                    Radio.AIRPLANE -> R.string.airplane
                })
                when (state.request.enabled) {
                    true -> getString(R.string.enable, name)
                    false -> getString(R.string.disable, name)
                    null -> name
                }
            }
            is State.Error -> getString(when (state) {
                State.Error.CALL_TARGET -> R.string.call_target
                State.Error.INVALID_NUMBER -> R.string.invalid_number
                State.Error.NARROW_SEARCH -> R.string.narrow_search
                State.Error.NO_CONTACT -> R.string.no_contact
                State.Error.UNKNOWN -> R.string.unknown
                State.Error.NAME -> R.string.name
                State.Error.MISSING -> R.string.missing_app
                State.Error.UNAVAILABLE -> R.string.unavailable
                State.Error.LOCKED -> R.string.locked
                State.Error.MATH -> R.string.math
                State.Error.ZERO -> R.string.zero
            })
        }
        if (state is State.Answer && ui.spoken.isChecked && resumed && !WakePanel.continuous) {
            voice.speak(state.text, language)
        }
        scheduleExpiry()
    }

    private fun renderWeb(step: WebStep): String {
        window.insetsController?.hide(WindowInsets.Type.ime())
        ui.scroll.scrollTo(0, 0)
        val message = when (step) {
            is WebStep.Review -> {
                val topic = step.topic
                val direct = !topic.browserOnly && ui.direct.visibility == View.VISIBLE
                if (direct && !ui.direct.isChecked) {
                    option(getString(R.string.allow_once)) {
                        if (session.state.value === step) ui.direct.isChecked = true
                    }
                } else if (direct) {
                    option(getString(R.string.lookup_wiki, topic.edition)) { session.lookup(step) }
                }
                option(getString(R.string.search_web)) { session.openWeb(step) }
                val note = if (direct) R.string.disclose_wiki else R.string.disclose_search
                getString(note, topic.text)
            }
            WebStep.Fetching -> getString(R.string.fetching)
            is WebStep.Result -> {
                val fact = step.fact
                if (fact == null) {
                    option(getString(R.string.search_web)) { session.openWeb(step) }
                    getString(R.string.unverified, step.topic.text)
                } else {
                    option(getString(R.string.view_page, fact.title)) { session.openWeb(step) }
                    getString(R.string.attributed, fact.extract)
                }
            }
        }
        option(getString(R.string.clear)) { if (session.state.value === step) clearSession() }
        return message
    }

    private fun requestAccess(source: CallStep, permission: String, code: Int) {
        if (session.state.value !== source || !resumed) return
        clearSession()
        requestPermissions(arrayOf(permission), code)
    }

    private fun destinationLabel(destination: Destination): String {
        val name = destination.name?.replace(Regex("""[\p{Cc}\p{Cf}]"""), " ")?.take(80)
        val number = "\u2066${destination.number}\u2069"
        return if (name == null) number else "$name\n$number"
    }

    private fun renderCall(step: CallStep): String {
        window.insetsController?.hide(WindowInsets.Type.ime())
        ui.scroll.scrollTo(0, 0)
        val heading = when (step) {
            CallStep.ContactsAccess -> {
                option(getString(R.string.allow_contacts)) {
                    requestAccess(step, Manifest.permission.READ_CONTACTS, 11)
                }
                R.string.contacts_access
            }
            is CallStep.Choose -> {
                step.matches.forEach { match ->
                    option(destinationLabel(match)) { session.chooseNumber(step, match) }
                }
                R.string.select_number
            }
            is CallStep.Review -> {
                val route = when (step.route) {
                    Route.DEFAULT -> R.string.manual_route
                    Route.SPEAKER -> R.string.speaker
                    Route.EARPIECE -> R.string.earpiece
                }
                ui.options.addView(TextView(this).apply {
                    textSize = 18f
                    text = listOfNotNull(destinationLabel(step.destination), getString(route),
                        if (step.fallback) getString(R.string.direct_failed) else null).joinToString("\n")
                    isSaveEnabled = false
                })
                option(getString(R.string.dial)) { session.call(step, false) }
                if (step.directAvailable) {
                    if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
                        option(getString(R.string.enable_direct)) {
                            requestAccess(step, Manifest.permission.CALL_PHONE, 12)
                        }
                    } else {
                        // Keep the final call action away from the first tap location.
                        if (step.confirming) option(getString(R.string.cancel_call)) { clearSession() }
                        option(getString(if (step.confirming) R.string.call_now else R.string.direct)) {
                            session.call(step, true)
                        }
                    }
                }
                if (step.confirming) R.string.confirm_call else R.string.review_call
            }
        }
        if (step !is CallStep.Review || !step.confirming) {
            option(getString(R.string.cancel_call)) { clearSession() }
        }
        return getString(heading)
    }

    private fun option(label: String, select: () -> Unit) {
        ui.options.addView(Button(this).apply {
            filterTouchesWhenObscured = true
            isSaveEnabled = false
            minHeight = (52 * resources.displayMetrics.density).toInt()
            text = label
            isAllCaps = false
            setOnClickListener { select() }
        })
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        if (appearance.quickAccess) {
            ui.quickHelp.setText(if (QuickAccess.show(this)) R.string.quick_help else R.string.quick_blocked)
        }
        if (ui.panel.visibility == View.VISIBLE) refreshAccess()
        if (!WakePanel.continuous) WakePanel.endMonitoring(this)
        acceptSpeech()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) acceptSpeech()
    }

    private fun acceptSpeech() {
        if (!resumed || !hasWindowFocus()) return
        WakePanel.take(this)?.let {
            clearSession()
            session.submit(it, Language.ENGLISH)
        }
    }

    override fun onPause() {
        resumed = false
        clearSession()
        ui.root.show(Phase.IDLE, true)
        super.onPause()
    }

    override fun onDestroy() {
        voice.stop()
        scope.cancel()
        super.onDestroy()
    }
}
