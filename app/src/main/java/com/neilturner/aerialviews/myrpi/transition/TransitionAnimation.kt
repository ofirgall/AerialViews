package com.neilturner.aerialviews.myrpi.transition

import android.animation.TimeInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing

/** The curve as a View animator's interpolator, for something appearing ([fadeIn]) or going away. */
fun TransitionCurve.interpolator(fadeIn: Boolean): TimeInterpolator =
    bezier(fadeIn)?.let { PathInterpolator(it.x1, it.y1, it.x2, it.y2) } ?: LinearInterpolator()

/** The same curve as a Compose easing, for the info block. */
fun TransitionCurve.easing(fadeIn: Boolean): Easing = bezier(fadeIn)?.let { CubicBezierEasing(it.x1, it.y1, it.x2, it.y2) } ?: LinearEasing
