package com.orqen.harness.voice

import android.speech.SpeechRecognizer

internal enum class CallRecognitionIssue { SILENCE, BUSY, LANGUAGE, PERMISSION, RECOVERABLE, UNAVAILABLE }

/** An engine that has just transcribed this pinned locale may have lost its service/model lease. */
internal fun callRecognitionIssue(error: Int, localeWorkedThisCall: Boolean): CallRecognitionIssue = when (error) {
    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> CallRecognitionIssue.SILENCE
    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> CallRecognitionIssue.BUSY
    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> CallRecognitionIssue.LANGUAGE
    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> if (localeWorkedThisCall) CallRecognitionIssue.RECOVERABLE
        else CallRecognitionIssue.LANGUAGE
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> CallRecognitionIssue.PERMISSION
    SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_CLIENT, SpeechRecognizer.ERROR_SERVER,
    SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> CallRecognitionIssue.RECOVERABLE
    else -> CallRecognitionIssue.UNAVAILABLE
}

/** One reacquisition per intentional turn. Room silence alone never restarts capture. */
internal fun recoverActiveRecognition(wakeOnly: Boolean, retried: Boolean, foreground: Boolean,
                                      issue: CallRecognitionIssue, speechBegan: Boolean): Boolean =
    !wakeOnly && !retried && foreground &&
        (issue in setOf(CallRecognitionIssue.BUSY, CallRecognitionIssue.RECOVERABLE) ||
            issue == CallRecognitionIssue.SILENCE && speechBegan)

/** Bound callback waits without mistaking startup or finalization for idle silence. */
internal object CallRecognitionTiming {
    const val READY_MILLIS = 6_500L
    const val FINAL_MILLIS = 5_000L
    const val REOPEN_MILLIS = 400L
    fun segmented(sdk: Int, initial: Boolean, recovering: Boolean) = sdk >= 33 && initial && !recovering
}
