package com.yohandeku32.nusamusic.ui

import android.content.res.ColorStateList
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.framework.CastButtonFactory
import com.yohandeku32.nusamusic.R

@Composable
internal fun ImmersiveCastButton(color: Color, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            MediaRouteButton(context).apply {
                val executor = ContextCompat.getMainExecutor(context)
                CastButtonFactory.setUpMediaRouteButton(context, executor, this)
                    .addOnFailureListener { isEnabled = false }
            }
        },
        update = { button ->
            val tint = color.toArgb()
            if (button.tag != tint) {
                button.tag = tint
                val indicator = ContextCompat.getDrawable(button.context, R.drawable.ic_aruna_cast_output)
                    ?.mutate()
                button.setRemoteIndicatorDrawable(indicator)
                indicator?.setTintList(
                    ColorStateList(
                        arrayOf(
                            intArrayOf(-android.R.attr.state_enabled),
                            intArrayOf(android.R.attr.state_checked),
                            intArrayOf()
                        ),
                        intArrayOf(color.copy(alpha = 0.26f).toArgb(), tint, color.copy(alpha = 0.68f).toArgb())
                    )
                )
            }
        }
    )
}
