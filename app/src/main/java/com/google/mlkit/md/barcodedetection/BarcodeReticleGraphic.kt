/*
 * Copyright 2020 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.mlkit.md.barcodedetection

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Paint.Style
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import ca.amandeep.bcbpscanner.R
import com.google.mlkit.md.camera.CameraReticleAnimator
import com.google.mlkit.md.camera.GraphicOverlay
import kotlin.math.ceil

internal class BarcodeReticleGraphic(overlay: GraphicOverlay) : BarcodeGraphicBase(overlay) {
    override val animationView = object : View(overlay.context) {
        private val pulse = CameraReticleAnimator(this)
        private val offset = resources.getDimensionPixelOffset(R.dimen.barcode_reticle_ripple_size_offset)
        private val stroke = resources.getDimensionPixelOffset(R.dimen.barcode_reticle_ripple_stroke_width)
        private val paint = Paint().apply {
            style = Style.STROKE
            color = ContextCompat.getColor(context, R.color.reticle_ripple)
        }
        private val opacity = paint.alpha
        private val bounds = RectF()

        init {
            val side = ceil(boxRect.width() + 2 * offset + stroke).toInt()
            layoutParams = FrameLayout.LayoutParams(side, side, Gravity.CENTER)
        }

        override fun onVisibilityAggregated(isVisible: Boolean) {
            super.onVisibilityAggregated(isVisible)
            if (isVisible) pulse.start() else pulse.cancel()
        }

        override fun onDetachedFromWindow() {
            pulse.cancel()
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            paint.alpha = (opacity * pulse.rippleAlphaScale).toInt()
            paint.strokeWidth = stroke * pulse.rippleStrokeWidthScale
            bounds.set(boxRect)
            bounds.offset(-left.toFloat(), -top.toFloat())
            val expansion = offset * pulse.rippleSizeScale
            bounds.inset(-expansion, -expansion)
            canvas.drawRoundRect(bounds, boxCornerRadius, boxCornerRadius, paint)
        }
    }
}
