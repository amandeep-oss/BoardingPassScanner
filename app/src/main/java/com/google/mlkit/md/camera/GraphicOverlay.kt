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

package com.google.mlkit.md.camera

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout
import androidx.annotation.MainThread

/** Keep the static guide and animated child in separate display lists. */
class GraphicOverlay(context: Context, attrs: AttributeSet) : FrameLayout(context, attrs) {
    init {
        setWillNotDraw(false)
    }

    abstract class Graphic protected constructor(overlay: GraphicOverlay) {
        protected val context: Context = overlay.context

        open val animationView: View? = null

        abstract fun draw(canvas: Canvas)
    }

    @set:MainThread
    var graphic: Graphic? = null
        set(value) {
            if (field === value) return
            field?.animationView?.let { removeView(it) }
            field = value
            value?.animationView?.let { addView(it) }
            invalidate()
        }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // Reticle geometry depends on the measured preview bounds.
        graphic = null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        graphic?.draw(canvas)
    }
}
