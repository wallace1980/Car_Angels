package com.carangels.app

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * A failure the owner can understand.
 *
 * It carries the id of a text instead of the text itself, so the reason appears in the language the app shows, even
 * when the owner changes the language afterwards.
 *
 * @param log what happened, in English, for the app log
 */
open class UserException(log: String, @StringRes val text: Int, private vararg val details: Any) : IOException(log) {
    fun explain(resources: Resources): String = resources.getString(text, *details)
}

/** The reason to show on screen. Failures of Android or a library keep their own words. */
fun Throwable.explain(resources: Resources): String = when (this) {
    is UserException -> explain(resources)
    is UnknownHostException, is ConnectException, is SocketTimeoutException -> resources.getString(R.string.problem_connection)
    else -> localizedMessage ?: toString()
}

@Composable
fun explain(problem: Throwable): String = problem.explain(LocalResources.current)
