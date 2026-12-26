package com.carangels.app.ui.car

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.carangels.app.R
import com.carangels.app.ui.theme.Accent
import com.carangels.app.voice.ListenProblem
import com.carangels.app.voice.Listener
import com.carangels.app.voice.SpeakerProblem

/** Starts listening, or ends it and sends the question. While listening, the circle behind it follows the voice. */
@Composable
fun MicrophoneButton(hearing: Listener.Hearing?, enabled: Boolean, onStart: () -> Unit, onFinish: () -> Unit) {
    val level by animateFloatAsState(hearing?.level ?: 0f, tween(120), label = "voice")
    val colors = Accent.LAVENDER.colors
    IconButton(if (hearing == null) onStart else onFinish, enabled = enabled) {
        if (hearing == null) {
            Icon(painterResource(R.drawable.ic_mic), stringResource(R.string.voice_ask))
        } else {
            Box(contentAlignment = Alignment.Center) {
                Box(Modifier.size(32.dp).graphicsLayer { scaleX = 1f + 0.45f * level; scaleY = 1f + 0.45f * level }.clip(CircleShape).background(colors.container))
                Icon(painterResource(R.drawable.ic_mic), stringResource(R.string.voice_done), tint = colors.ink)
            }
        }
    }
}

/** A line above the input field about listening or reading, with at most one thing to do about it. */
@Composable
private fun VoiceLine(text: String, action: String?, isProblem: Boolean, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            Modifier.weight(1f).padding(vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = if (isProblem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        action?.let { TextButton(onAction) { Text(it) } }
    }
}

@Composable
fun VoiceStatus(viewModel: CarViewModel, reading: Boolean, speaker: SpeakerProblem?, microphoneBlocked: Boolean, onAllowOnline: () -> Unit) {
    val context = LocalContext.current
    val language = viewModel.language.current.ownName
    if (reading) VoiceLine(stringResource(R.string.speak_reading), stringResource(R.string.speak_stop), isProblem = false, viewModel::stopReading)
    when (speaker) {
        SpeakerProblem.NO_ENGINE -> VoiceLine(stringResource(R.string.speak_no_engine), stringResource(R.string.ok), isProblem = true, viewModel::forgetSpeakerProblem)
        SpeakerProblem.NO_VOICE -> VoiceLine(stringResource(R.string.speak_no_voice, language), stringResource(R.string.speak_install), isProblem = true) {
            viewModel.forgetSpeakerProblem()
            context.open(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
        }
        null -> Unit
    }
    if (microphoneBlocked) {
        VoiceLine(stringResource(R.string.voice_permission), stringResource(R.string.voice_permission_open), isProblem = true) {
            context.open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        }
    }
    when (val problem = viewModel.listenProblem) {
        ListenProblem.NothingHeard -> VoiceLine(stringResource(R.string.voice_nothing), null, isProblem = false) {}
        ListenProblem.NoService -> VoiceLine(stringResource(R.string.voice_none), null, isProblem = true) {}
        ListenProblem.LanguageComing ->
            VoiceLine(stringResource(R.string.voice_coming, language), stringResource(R.string.voice_use_online), isProblem = false, viewModel::askForOnline)
        ListenProblem.NoConnection -> VoiceLine(stringResource(R.string.voice_connection), null, isProblem = true) {}
        is ListenProblem.Other -> VoiceLine(stringResource(R.string.voice_failed, problem.code), null, isProblem = true) {}
        ListenProblem.NeedsOnline -> AlertDialog(
            onDismissRequest = viewModel::forgetListenProblem,
            title = { Text(stringResource(R.string.voice_online_title)) },
            text = { Text(stringResource(R.string.voice_online_body, language)) },
            confirmButton = { TextButton(onAllowOnline) { Text(stringResource(R.string.voice_online_allow)) } },
            dismissButton = { TextButton(viewModel::forgetListenProblem) { Text(stringResource(R.string.cancel)) } },
        )
        null -> Unit
    }
}

private fun Context.open(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Every phone has general settings.
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}
