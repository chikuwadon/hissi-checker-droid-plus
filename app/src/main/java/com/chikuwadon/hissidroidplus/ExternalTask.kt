package com.chikuwadon.hissidroidplus

import android.app.Activity
import android.content.Intent

/** Outbound only. Keep the reader's own task and history, including chooser targets. */
internal fun Intent.forExternalTask(): Intent = addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

internal fun Activity.startExternal(intent: Intent) {
    startActivity(intent.forExternalTask())
}
