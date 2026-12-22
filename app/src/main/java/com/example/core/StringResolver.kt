package com.example.core

import android.content.Context
import androidx.annotation.StringRes

/**
 * Activity-free string resolver so ViewModels and domain helpers can load localized
 * messages from Android resources while staying decoupled from UI contexts.
 */
fun interface StringResolver {
    fun get(@StringRes resId: Int, vararg args: Any): String
}

class ContextStringResolver(context: Context) : StringResolver {
    private val appContext = context.applicationContext ?: context

    override fun get(@StringRes resId: Int, vararg args: Any): String =
        if (args.isEmpty()) appContext.getString(resId) else appContext.getString(resId, *args)
}
