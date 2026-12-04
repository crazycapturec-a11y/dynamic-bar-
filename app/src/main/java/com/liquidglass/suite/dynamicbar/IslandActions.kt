package com.liquidglass.suite.dynamicbar

import android.content.Context
import android.content.Intent
import com.liquidglass.suite.dynamicbar.sources.CallActions
import com.liquidglass.suite.dynamicbar.sources.MediaActions

enum class IslandAction {
    PlayPause,
    Next,
    Previous,
    Answer,
    Decline,
    OpenSource,
    DismissNotice,
    CancelTimer,
}

/** Routes taps inside the island to the right system action. */
object IslandActions {

    fun handle(context: Context, action: IslandAction) {
        when (action) {
            IslandAction.PlayPause -> MediaActions.toggle()
            IslandAction.Next -> MediaActions.next()
            IslandAction.Previous -> MediaActions.previous()
            IslandAction.Answer -> CallActions.answer(context)
            IslandAction.Decline -> CallActions.decline(context)
            IslandAction.DismissNotice -> IslandController.clearNotice()
            IslandAction.CancelTimer -> IslandController.cancelTimer()
            IslandAction.OpenSource -> openSource(context)
        }
    }

    private fun openSource(context: Context) {
        val content = IslandController.content.value
        if (content is IslandContent.Call) {
            CallActions.openDialer(context)
            return
        }

        val target = when (content) {
            is IslandContent.Music -> content.packageName
            is IslandContent.Notice -> content.packageName
            else -> null
        }
        IslandController.clearNotice()

        val intent = target?.let { context.packageManager.getLaunchIntentForPackage(it) }
            ?: Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)

        runCatching {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
